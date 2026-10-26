# Chess Vision Native Lab — validation plan

This document defines the acceptance tests required before describing the app as reliable on a real Android device. CI compilation is necessary, but is not device validation.

## A. Android lifecycle and recovery

- [ ] Fresh install; launch; grant overlay permission; return to the app; grant MediaProjection once.
- [ ] Start a session and choose Chess.com from Android's capture picker, where available. Verify the Chess.com Play Store app can be captured, not only a browser.
- [ ] Return to Chess Vision while capture remains active; verify the floating panel and foreground notification stay responsive.
- [ ] Deny or cancel each permission independently and verify the app returns to an actionable screen without a crash.
- [ ] Force a recognizer exception, a WASM/model load failure, a stalled frame callback, and a WebView renderer restart. The capture session must remain alive while recovery is attempted; diagnostics must show the underlying failure.
- [ ] Resize or rotate the captured app. If the new capture surface cannot be made, verify the prior surface is restored or the app explains why capture genuinely cannot continue.
- [ ] Hide/reopen the captured app and stop/restart the service. No old move or evaluation may remain visible as if current.

## B. Position recognition and synchronization

Build a labeled corpus from Chess.com Android screenshots. Each sample needs the exact board crop, 64-square piece labels, expected placement FEN, whose turn, and board orientation. Include several Chess.com themes, piece sets, display scales, colors, both sides, animations, arrows/highlights, clocks, endgames, checks, promotions, castling, en passant, captured pieces, dialogs, and partially obscured/non-board screens.

For each sample report:
- exact-placement accuracy (all 64 squares correct);
- per-square and per-piece precision/recall;
- false-accept rate for a wrong FEN (especially if it contains both kings);
- abstention rate for uncertain/no-board frames;
- orientation and side-to-move accuracy;
- p50/p95 recognition latency and peak memory.

Do not count an uncertain/no-board result as a wrong accepted FEN; report it separately as an abstention. A structurally valid FEN can still be visually wrong.

## C. Position history and engine publication

- [ ] Play moves from the initial position and compare the app's full FEN (not just piece placement) against a reference chess library after every move.
- [ ] Start midgame and explicitly confirm who moves. Verify the app does not silently invent castling or en-passant history.
- [ ] Miss one, two, and three or more consecutive visual updates. The tracker may recover only when the resulting position can be reconciled by legal moves; otherwise it must demand resynchronization.
- [ ] Switch player color and board orientation during a session. Previous engine lines and evaluations must clear immediately.
- [ ] Simulate slow/cancelled/failed engine searches and change the position before a search finishes. A stale line must never be displayed for the new position; transient engine failure must be retryable.

## D. Local engine and performance

- [ ] Disable Wi-Fi/mobile data and confirm recognition and analysis still work after install.
- [ ] Verify the packaged Stockfish binary/version and network (NNUE) actually used; record engine options, Android ABI, device temperature, latency, and memory.
- [ ] Compare the installed engine against a pinned reference engine on a fixed EPD suite with identical time/depth constraints. Report best-move agreement, score drift, nodes/second, and solved tactical positions.
- [ ] If measuring playing Elo, use repeated, randomized games against fixed opponents and disclose time control, opening book, hardware, color balance, draw adjudication, and confidence interval. Engine benchmarks or a successful APK build alone do not establish playing Elo.

## E. Statistical confidence

Report sample size and the raw confusion matrix, not only a percentage. With zero errors in N independent representative trials, the approximate 95% upper bound on error probability is 3/N; roughly 300 clean trials place that bound near 1%. Independence and representativeness matter: repeated frames of one board are not 300 independent positions.

## Release gate

A release candidate must pass static architecture audit, JavaScript tests, Android Gradle build, APK asset checks, and the real-device tests above. No real-device pass or recognition-accuracy percentage should be claimed until the test logs and labeled corpus exist.
