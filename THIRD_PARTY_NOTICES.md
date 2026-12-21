# Third-party software notices

Chess Vision Native Lab uses the following projects. Their licenses and any upstream license text remain applicable to those components. See `LICENSE` for this application's GPL-3.0 license and the linked upstream repositories for current source.

## Stockfish 19 (official Android ARM64 universal build)

- Upstream source: https://github.com/official-stockfish/Stockfish/tree/sf_19
- Official release: https://github.com/official-stockfish/Stockfish/releases/tag/sf_19
- Android binary: `stockfish-android-arm64-universal.tar.gz`
- License: GNU General Public License v3.0 (GPL-3.0); see the upstream `COPYING` file.
- The binary is downloaded unchanged from the official release. Its archive SHA-256 is pinned and verified by the V9 GitHub Actions workflow.
- The corresponding official source tag is `sf_19`; the app must retain this source link and GPL notice with every distributed binary.

## Stockfish 19 NNUE network

- File: `nn-1a298aa575a0.nnue`
- Source: https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue
- SHA-256: `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`
- The Stockfish networks repository identifies the network files as CC0: https://github.com/official-stockfish/networks

## Fenshot 0.1.5

- Source: https://github.com/scoriiu/fenshot
- Package: `@scoriiu/fenshot`
- License: MIT
- Used for chessboard detection, per-square classification, placement/FEN conversion, and the ONNX tile model. Its README credits `Elucidation/tensorflow_chessbot` for the original board-detection algorithm (MIT).

## ONNX Runtime Web 1.26.0

- Source: https://github.com/microsoft/onnxruntime
- Package: `onnxruntime-web`
- License: MIT
- Used to run the Fenshot ONNX model in a local WebView/WASM runtime.

## chess.js 1.4.0

- Source: https://github.com/jhlywa/chess.js
- Package: `chess.js`
- License: BSD 2-Clause
- Used to validate legal moves and reconcile visual board changes.

## esbuild 0.25.10

- Source: https://github.com/evanw/esbuild
- Package: `esbuild`
- License: MIT
- Used to bundle the local recognition bridge for Android WebView.

## AndroidX WebKit / Kotlin coroutines

- AndroidX WebKit: https://developer.android.com/jetpack/androidx/releases/webkit
- Kotlin coroutines: https://github.com/Kotlin/kotlinx.coroutines
- Their upstream license files and notices are retained through the normal dependency packaging; consult the upstream artifacts for their applicable Apache-2.0 notices.

## Overlay reference inspected

- https://github.com/MAJ0XTN/floating-bubble-android (MIT)
- Reviewed as an Android overlay/CI reference. Its source is not copied into this project.
