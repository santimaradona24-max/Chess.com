# Chess Vision V9 — Stockfish 19

**Versión Android:** `9.0.0-stockfish19` · **versionCode:** `17`  
**Base:** Chess Vision 0.8.0 Emerald · **rama:** `vision-v9-stockfish19`

V9 conserva la aplicación y el tablero flotante de Emerald, cambia el motor a Stockfish 19 oficial y reduce el tamaño del minitablero un **10 %**. Mantiene el mismo `applicationId` (`org.chessvision.diagnostics`) para permitir la actualización sobre la instalación firmada anterior.

## Cambios de V9

- **Motor:** Stockfish 19 oficial, compilación Android ARM64 universal descargada desde el release oficial `sf_19`.
- **Red neuronal:** `nn-1a298aa575a0.nnue` (red completa de Stockfish 19), con verificación SHA-256 antes de incluirla y también al instalarla en el almacenamiento privado.
- **UCI local:** el motor se ejecuta en el dispositivo; no se envían posiciones a un servicio externo.
- **Ajustes para el teléfono:** un hilo de búsqueda, Hash de 32 MB y MultiPV 1. Cada jugada conserva el límite de búsqueda de 650 ms; la evaluación usada para las estimaciones Elo conserva 350 ms.
- **Tablero flotante:** todos los tamaños se escalan al 90 %. El valor inicial pasa de 184 dp a 166 dp. Los tamaños guardados de la versión anterior se migran una sola vez, sin alterar la posición ni el resto de la partida.
- **Identidad:** nombre visible Chess Vision V9, con el mismo paquete Android y contador de versión incrementado a 17.

## Motor y arquitectura

El flujo de compilación obtiene el ejecutable `stockfish-android-arm64-universal.tar.gz` del release oficial Stockfish 19 y comprueba su SHA-256:

`ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426`

La red neuronal oficial se obtiene como `nn-1a298aa575a0.nnue`, con tamaño esperado de 98.511.183 bytes y SHA-256:

`1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`

El ejecutable se empaqueta como `lib/arm64-v8a/libstockfish.so`. Android lo extrae a `nativeLibraryDir`, desde donde el servicio lo inicia como proceso UCI; así no se ejecuta un binario copiado al directorio privado de datos, algo que Android moderno puede bloquear. El workflow fija y verifica el hash del ejecutable antes de incluirlo. En el primer inicio, V9 copia únicamente la red neuronal al directorio privado, comprueba su tamaño y SHA-256 y la reutiliza en los inicios siguientes. El motor requiere Android ARM64 (`arm64-v8a`).

El motor selecciona automáticamente las instrucciones disponibles en el procesador mediante la compilación universal oficial. Se limita a un hilo y 32 MB de Hash para mantener el consumo bajo control. Stockfish busca la mejor jugada dentro del tiempo asignado y prioriza las líneas de mate forzado cuando las encuentra; no existe un botón o parámetro que garantice encontrar mate en cualquier posición dentro de un tiempo fijo.

## Compilación del APK

El workflow `.github/workflows/build-apk.yml` construye V9 en GitHub Actions:

1. Descarga y verifica el ejecutable oficial de Stockfish 19 y la red NNUE.
2. Ejecuta `testDebugUnitTest`, incluidas las pruebas del parser UCI y las reglas del tablero.
3. Compila `assembleDebug`.
4. Verifica la firma del APK y publica el artefacto.

Para compilar V9, ejecutá **Actions → Build Chess Vision V9 · Stockfish 19 APK** en la rama `vision-v9-stockfish19`. Para una actualización sobre la app existente, el workflow debe disponer de los secretos persistentes de firma `CV_SIGNING_KEYSTORE_B64`, `CV_SIGNING_STORE_PASSWORD`, `CV_SIGNING_ALIAS` y `CV_SIGNING_KEY_PASSWORD`. Sin esa clave, el workflow genera un APK de prueba que no puede instalarse encima de la versión firmada anterior.

El APK resultante se conserva como artefacto de GitHub Actions. No se debe considerar listo para distribución hasta comprobar la instalación y el arranque del motor en un dispositivo ARM64 real.

## Fuentes y licencia

- Stockfish 19, release oficial: https://github.com/official-stockfish/Stockfish/releases/tag/sf_19
- Código fuente correspondiente: https://github.com/official-stockfish/Stockfish/tree/sf_19
- Red neuronal oficial: https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue
- Licencia del motor: GNU GPL v3. Ver `THIRD_PARTY_NOTICES.md`.

El ejecutable distribuido es el binario oficial para Android ARM64; el proyecto no modifica el código de Stockfish. Se conservan la atribución, la licencia y los enlaces al código fuente correspondiente.
