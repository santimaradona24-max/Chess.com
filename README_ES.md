# Chess Vision V10 · Stockfish 19

**Versión:** `10.0.0-stockfish19` · **Paquete:** `org.chessvision.diagnostics.v10` · **ABI:** Android ARM64.

V10 es una aplicación Android de práctica con tablero flotante y un rival local basado en Stockfish 19 oficial. Se instala en paralelo y no reemplaza Chess Vision Emerald ni la V9.

## Cambios de V10

- Stockfish 19 oficial para ARM64 con NNUE completa, verificados por SHA-256 en el proceso de compilación y durante el arranque.
- Dos hilos de búsqueda y 64 MB de hash.
- Tiempo adaptativo por jugada: 1,2 s, 1,8 s, 2,4 s o 3,2 s según la cantidad de respuestas legales de la posición. El recuento de jugadas es una aproximación económica de complejidad, no un detector táctico.
- Evaluación de calidad por pérdida media en centipeones y recuento de imprecisiones, errores y errores graves.
- Se eliminó la conversión arbitraria a Elo. El proyecto no muestra una puntuación Elo sin calibración con partidas humanas y controles de tiempo definidos.
- Se eliminaron del flujo activo la captura de pantalla, el reconocedor WebView, la superposición antigua y el panel de diagnóstico que no utilizaba el lanzador V9.

## Cómo interpreta las jugadas

Stockfish evalúa la posición completa. Los jaques que conducen a mate tienen prioridad sobre las ganancias materiales ordinarias; un jaque que pierde material o fuerza una posición peor no se prioriza solo por ser jaque. El motor busca minimizar la pérdida material cuando eso mejora la evaluación global, pero el tiempo de búsqueda sigue siendo limitado.

La pérdida en centipeones compara la evaluación antes y después de una jugada desde la perspectiva del mismo bando. Es una métrica de calidad de jugada, no una equivalencia directa con Elo. El resumen aparece cuando hay al menos ocho jugadas evaluadas.

## Compilación

El workflow `.github/workflows/build-apk.yml`:

1. Descarga el paquete oficial Stockfish 19 ARM64.
2. Verifica el hash del paquete y de la red NNUE.
3. Compila la aplicación y ejecuta los tests unitarios.
4. Comprueba el nombre del paquete, la versión, el binario ARM64 y la red NNUE incluidos en el APK.
5. Verifica la firma y publica `Chess-Vision-V10-Stockfish19.apk` en el Release `v10.0.0-stockfish19`.

La compilación de CI no sustituye la prueba de instalación y rendimiento en el teléfono físico. No se declara un Elo de juego ni una fuerza medida sin una serie de partidas de referencia.

## Fuentes

- Stockfish 19 oficial: https://github.com/official-stockfish/Stockfish/releases/tag/sf_19
- Código fuente Stockfish 19: https://github.com/official-stockfish/Stockfish/tree/sf_19
- Red NNUE oficial: https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue
- Biblioteca de reglas de ajedrez: https://github.com/cvb941/kchesslib
- AndroidSVG: https://github.com/BigBadaboom/androidsvg

Ver `THIRD_PARTY_NOTICES.md` para los componentes externos y sus avisos.
