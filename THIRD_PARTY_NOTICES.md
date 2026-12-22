# Third-party software notices

Chess Vision V10 includes the following third-party components. Upstream projects retain their own copyright and license terms; consult the linked source repositories and the notices distributed with their artifacts.

## Stockfish 19

- Official source: https://github.com/official-stockfish/Stockfish/tree/sf_19
- Official Android ARM64 release: https://github.com/official-stockfish/Stockfish/releases/tag/sf_19
- License: GNU GPL v3.0 (see upstream `COPYING`).
- The workflow downloads the official release without modifying the engine executable and verifies the pinned archive SHA-256 before packaging it.

## Stockfish 19 NNUE network

- File: `nn-1a298aa575a0.nnue`
- Source: https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue
- SHA-256: `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`
- Upstream networks repository: https://github.com/official-stockfish/networks

## KChessLib

- Source: https://github.com/cvb941/kchesslib
- Maven artifact: `io.github.cvb941:kchesslib:1.0.5`
- Used for board state, legal moves, move generation and FEN handling.

## AndroidSVG

- Source: https://github.com/BigBadaboom/androidsvg
- Maven artifact: `com.caverock:androidsvg-aar:1.4`
- Used to render the bundled chess-piece SVG artwork.

## Kotlin Coroutines

- Source: https://github.com/Kotlin/kotlinx.coroutines
- Maven artifact: `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2`
- Used for background engine and review work.

## Chess-piece artwork

See `app/src/main/assets/pieces/NOTICE.txt` for the artwork source and its attribution/license terms.
