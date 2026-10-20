# Third-party software notices

Chess Vision Native Lab uses the following projects. Their licenses and any upstream license text remain applicable to those components. See `LICENSE` for this application's GPL-3.0 license and the linked upstream repositories for current source.

## Stockfish Multiplatform Lite 0.1.0

- Source: https://github.com/Axl-Lvy/Stockfish-Multiplatform
- Artifact: `fr.axl-lvy:stockfish-multiplatform-lite:0.1.0`
- License: GNU General Public License v3.0 (GPL-3.0)
- This dependency bundles the Stockfish chess engine and is distributed as a native library. The app repository and releases must preserve the applicable license, notices, and corresponding source obligations.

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
