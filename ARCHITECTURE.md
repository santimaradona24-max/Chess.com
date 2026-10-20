# Chess Vision Native Lab — technical architecture and audit

## Decision summary

The app uses native Android components for lifecycle and screen access, with the existing Fenshot browser-side recognizer embedded in a locked-down WebView for the initial prototype. This avoids reimplementing the recognition model and board-detector algorithm in Kotlin before measuring the full pipeline. Stockfish runs through a native Kotlin/Android library and does not require an external analysis server.

```text
User consent
   └─ MediaProjection session
       └─ VirtualDisplay → ImageReader (latest frame only)
           └─ downscale + JPEG in memory
               └─ local WebView / Fenshot / ONNX Runtime WASM
                   └─ per-square confidence + board plausibility
                       └─ stable placement gate (2 consecutive observations)
                           └─ legal move reconciliation (1 or 2 plies)
                               └─ position ID / conflated analysis channel
                                   └─ local Stockfish
                                       └─ overlay UI, only if response is current
```

## Repository comparison and selected components

| Candidate | What it solves | Decision | License / caveats |
|---|---|---|---|
| [scoriiu/fenshot](https://github.com/scoriiu/fenshot) | Board detection, tile classifier, FEN placement, per-tile confidence, orientation heuristic, real screenshot tests | Reuse published `@scoriiu/fenshot` package and its ONNX model | MIT. Browser-oriented; the Android integration must package JS, model, and ONNX Runtime WASM locally. It does not infer hidden move history. |
| [Axl-Lvy/Stockfish-Multiplatform](https://github.com/Axl-Lvy/Stockfish-Multiplatform) | Native Stockfish 18 engine packaged for Android and a coroutine-friendly Kotlin API | Use published `fr.axl-lvy:stockfish-multiplatform-lite:0.1.0` | GPL-3.0. Preserve source and notices when distributing. API supports a single engine instance; this app uses one bounded local search. |
| [MAJ0XTN/floating-bubble-android](https://github.com/MAJ0XTN/floating-bubble-android) | Overlay lifecycle, permissions, and CI builds on Android 5–16 | Evaluated as a reference; the app keeps its own overlay service rather than importing unrelated keyboard/accessibility actions | MIT. Its action injection features are not needed by Chess Vision. |
| [Elucidation/tensorflow_chessbot](https://github.com/Elucidation/tensorflow_chessbot) | Original board-gradient detection method | Indirect algorithm lineage through Fenshot; not separately integrated | MIT; Fenshot's own README credits this origin. |

The repositories were compared for their role in the architecture; this project does not claim to be a fork of any one of them. Reuse occurs through published packages where practical, with notices listed in `THIRD_PARTY_NOTICES.md`.

## Audit findings fixed in this iteration

1. **Live capture is real, not manual image upload.** `MediaProjection`, `VirtualDisplay`, and `ImageReader` are wired in `ScreenCaptureService`. Frames are sampled at a 450 ms target interval and oldest frames are discarded while processing is busy. The actual rate depends on analysis cost.
2. **The first ZIP was incomplete for runtime recognition.** The HTML shell existed but generated JS/model/WASM files were missing, and the workflow never invoked the web-recognizer build. CI now installs Node dependencies, runs tests, builds assets, verifies all four generated files and only then builds the APK.
3. **ONNX Runtime asset names were inconsistent with the selected current package.** The builder/bridge now refer to `ort-wasm-simd-threaded.mjs` and `.wasm`, and local asset responses add COOP/COEP isolation headers. CSP allows WebAssembly compilation. Device verification remains required because WebView behavior varies by Chromium/OEM versions.
4. **Bitmap ownership bug.** `Bitmap.createBitmap` can return the source when no crop is required; the previous implementation could recycle the object it was about to use. Cleanup now checks identity.
5. **WebView teardown bug.** A view attached with `WindowManager.addView` must be removed through `WindowManager` rather than treating its parent as a `ViewGroup`. Service destruction now removes the attached view, unregisters its JS bridge, and destroys it.
6. **Stale analysis work.** When a new verified position supersedes an active engine search, the service asks Stockfish to stop and discards results tagged with older position IDs.
7. **License resources.** Removed blanket exclusions that stripped `META-INF/LICENSE*` and `META-INF/NOTICE*` resources; added GPL-3.0 source license and a third-party notice file.
8. **Test coverage.** Added state-tracker cases for castling, en-passant, and promotion. They must run in the CI with the pinned npm package graph.

## Position correctness rules

- A visual observation is not a chess move. The position state only advances when an observation has plausible kings, sufficient classifier confidence, appears in two consecutive reads, and matches one or two legal plies from the prior trusted state.
- If not, the tracker enters `resync-required`; it must not guess side-to-move or commit a questionable FEN.
- The engine result has a monotonically increasing request ID. Older analysis results cannot overwrite a newer state. Requests are conflated so slow analysis cannot form an unbounded queue.
- Starting from a mid-game screenshot loses information that is not encoded in the pieces: castling rights, en-passant target, halfmove clock, repetitions, and the previous move history. We deliberately do not invent those facts. PGN/move-list parsing is a future module if complete history is needed.

## Mobile start/stop UX

- The launcher has one **Start to play** action. If overlay permission is missing, the app opens Android settings and resumes the same action after the user returns.
- After explicit MediaProjection consent, Android 14+ may bring the selected target application (Chess.com) to the foreground instead of returning to Chess Vision. Treat this foreground handoff as expected platform behavior, not proof of a crash.
- The floating bubble is a utility control, not a tutorial. Tapping the panel's `×` collapses it to the bubble without stopping capture; **Detener sesión** stops capture and removes the overlay.
- The current-session panel exposes side-to-move controls only when the board tracker loses synchronization. A target-app capture does not include other apps' overlay pixels in its app-only frame; full-display capture can include overlays, so keep the bubble away from the board if using that mode.

## MediaProjection / service lifecycle invariants

- Capture begins only after a user-started MediaProjection consent flow and foreground-service promotion.
- Each `Image` is closed in `finally`. Frames are latest-only; no screenshot is saved to persistent storage by default.
- Projection stop, resize failure, explicit stop, revoked overlay permission, WebView renderer termination, and service destruction all release `VirtualDisplay`, `ImageReader`, `MediaProjection`, recognizer WebView, handler thread, and engine work where possible.
- The `ImageReader` queue is drained before any readiness/visibility gates. On Android 14+ single-app capture, visibility callbacks pause analysis and invalidate the previous engine result while the chosen app is hidden.
- The JS recognizer has a three-consecutive-failures circuit breaker. It stops the native session instead of retrying a broken model/WASM runtime every 450 ms.
- Results from an older search/session are ignored; CPU work is kept outside the main UI thread.
- External WebView network requests are blocked. The recognizer JS, model, and WASM runtime are packaged locally; screen frames are passed to the local WebView as an in-memory data URL.

## Known risks / remaining gates

- **No claim of perfect recognition.** Fenshot is trained and tested across many themes, but mobile browser scaling, animations, arrows, selected-square highlights, partial occlusion and unusual board skins must be exercised with real frames from the target handset.
- Sampling target is ~2.2 frames/sec maximum before compute throttling; practical recognition latency must be measured. Two stable reads improve confidence but add delay.
- At a mid-game baseline, castling rights are unknown. Current conservative FEN disables castling unless the start position is visible. For complete move support, parse a move list/PGN or add a dedicated history-recovery/resync workflow.
- Android's system may present app-only vs full-screen capture. The intended path is to select Chess.com alone so overlay UI is not part of the captured image; full-display capture is a fallback. The handoff, visibility callbacks, and selection flow must be verified on the target device and Android version.
- COOP/COEP + threaded WASM must be smoke-tested in the device's installed WebView. If the runtime cannot initialize `SharedArrayBuffer`, fail visibly rather than keep reporting recognizer-ready.
- OEM battery management may stop foreground services after long periods. Xiaomi/MIUI/HyperOS must be tested in real use.
- The overlay may be hidden by secure windows, OS dialogs, keyboards, or app/system policies. The apparent app switch after selecting Chess.com in Android's app-sharing picker is expected; actual process crashes still need device logcat evidence.
- GPL-3.0 dependency means distribute this project with compatible source/notice obligations; do not silently repackage a proprietary APK.

## CI acceptance gates

1. `npm test` passes.
2. recognizer JS, ONNX model and both WASM files exist after packaging.
3. `gradle clean assembleDebug` succeeds with JDK 17 / SDK 36.
4. the generated APK artifact is present and downloadable.
5. Before a release is called device-ready: install it on an actual Redmi 14C / HyperOS handset, validate overlay + MediaProjection consent, recognize a live board from app/browser content, verify special moves, check latency, close/restart services and inspect memory/thermal behavior.
