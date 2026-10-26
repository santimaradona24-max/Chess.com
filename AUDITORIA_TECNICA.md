# Auditoría técnica de Chess Vision Native Lab

Fecha de auditoría: 2026-10-25

## Alcance

Revisión estática de los módulos Kotlin/Android, el puente de reconocimiento JavaScript/WebView, la validación de posiciones, el seguimiento de jugadas, el motor Stockfish y el empaquetado del modelo ONNX. La revisión remota del código no sustituye una prueba de extremo a extremo en un Redmi 14C; no se dispone de Logcat ni de una sesión real del dispositivo desde este entorno.

## Hallazgos y severidad

### Crítico — la sesión se detenía por fallos transitorios del reconocedor

- `web-recognizer/src/bridge.js`: al acumular tres excepciones consecutivas, se emitía `recognizer-fatal-error` y se abría un circuito que no volvía a intentar reconocer.
- `app/src/main/java/com/chessvision/lab/ScreenCaptureService.kt`: el estado fatal llevaba a `stopCaptureResources()`, `stopForegroundCompat()` y `stopSelf()`. Una excepción de carga ONNX, WASM o inferencia podía terminar la sesión completa.
- Separación correcta de estados: `uncertain` por confianza baja o por una distribución de piezas dudosa no llama por sí mismo a `stopSelf()`. Sin Logcat no se puede asegurar que ese estado sea la causa directa del cierre observado; el cierre posterior sí es compatible con la ruta fatal y con el tiempo de espera de fotograma que también detiene el servicio.

**Corrección implementada en la rama de auditoría:** tras tres excepciones consecutivas, el puente descarta el runtime fallido y programa un reinicio con espera exponencial limitada. El servicio Android conserva MediaProjection y el usuario dispone de una acción manual para reintentar. Se agregaron identificadores de generación por WebView para ignorar callbacks tardíos de un reconocedor destruido; el contador de reintentos solo se restablece tras completar una lectura real. La lectura incierta sigue siendo un estado de observación, no una orden de terminar la sesión.

**Detalle de integración importante:** Fenshot 0.1.5 declara `warmUp(): void` y traga fallos del precargado. Por eso `await warmUp()` no certifica que el modelo esté listo. La app ahora informa “reconocimiento en carga” hasta que la inferencia devuelva un estado de lectura y deja que la promesa real de `recognize()` active la ruta de recuperación cuando hay un error.

### Alto — el primer fotograma podía terminar toda la sesión

- El tiempo de espera de reconocimiento era de 8 segundos. Si el WebView/ONNX quedaba lento en frío o no invocaba el callback final, se detenía el servicio, sin reiniciar el runtime.
- El código del callback `onPageFinished` también detenía el servicio inmediatamente si `window.ChessVision.scan` no estaba visible en una comprobación inicial. No había recuperación de carga del bundle.

**Corrección implementada en la rama de auditoría:** el servicio conserva la sesión MediaProjection si falla el arranque del WebView y reconstruye el WebView después de fallos de inicialización, cierre del renderer o timeout de fotograma. El tiempo de espera se elevó de 8 a 20 segundos para tolerar cargas iniciales pesadas. Se limita el reintento automático a tres reinicios consecutivos sin una lectura exitosa y se muestra una opción manual; los callbacks de generaciones antiguas son descartados. Los errores de lectura no deben revocar el permiso ni cerrar toda la captura.

### Alto — FEN exacto no siempre recuperable solo desde una captura

- `buildConservativeFen` conserva derechos de enroque completos únicamente en la posición inicial y usa `-` para capturas que empiezan a mitad de partida; también escribe el campo de captura al paso como `-` y reinicia contadores.
- Eso evita inventar historia, pero si la aplicación se inicia a mitad de partida puede excluir un enroque legal o una captura al paso que dependan de movimientos previos. Ningún clasificador de imagen puede inferir esos datos históricos de una captura aislada.
- Si la sesión ve la posición inicial y luego sigue los movimientos legales, `PositionTracker` conserva mejor el estado histórico; si pierde más de dos plies, pide resincronización en lugar de inventar una jugada.

**Pendiente para precisión máxima:** añadir una vía explícita de corrección/sincronización del estado histórico cuando se entra a mitad de partida y distinguir en la interfaz “posición visual reconocida” de “historial legal completo”.

### Medio — orientación ambigua cuando faltan señales de peones

- Fenshot infiere si el tablero está girado usando la dirección media de avance de los peones. Su documentación indica que, si falta uno de los colores de peones o la señal empata, conserva la lectura con blancas abajo y deja la corrección al usuario.
- El prototipo actual no tiene un selector independiente para fijar orientación del tablero (blancas abajo/negras abajo). El selector de color del jugador no corrige necesariamente la orientación física si el usuario giró el tablero manualmente.
- **Implementado en la rama de auditoría:** la pantalla principal y el panel flotante ofrecen orientación automática/blancas abajo/negras abajo. Un cambio de orientación invalida el análisis viejo, descarta el historial de coordenadas anterior y solicita confirmar quién mueve antes de volver a analizar la posición. Hay una prueba unitaria del tracker para impedir que se reutilice la historia previa.
- **Pendiente de validación real:** probar los tres modos sobre capturas guardadas de Chess.com, incluidos finales con pocos o ningún peón, antes de afirmar una tasa de acierto.

### Alto — color del jugador no garantizado cuando la inferencia es débil

- `inferPlayerColor` se basa en orientación y distribución de peones; devuelve `null` si la señal es insuficiente.
- En el puente nativo, el filtro de “solo mi turno” se aplicaba únicamente cuando el color ya era conocido. Si era `null`, podía analizar posiciones de ambos bandos en lugar de pedir confirmación.

**Implementado en la rama de auditoría:** la pantalla principal y el panel flotante permiten seleccionar automático/blancas/negras. Si el color queda desconocido en automático, se detiene el análisis específico del usuario y se solicita confirmación en lugar de recomendar movimientos del rival.

### Medio — detección de pantalla y gestión de recursos

- La captura utiliza `ImageReader`, convierte cada fotograma a `Bitmap`, reduce tamaño y lo envía como JPEG/base64 al WebView. Se añadieron rutas de liberación ante fallos en copia de píxeles y reducción de tamaño; sigue pendiente medir memoria, latencia y pérdida de fotogramas en el dispositivo objetivo.
- Se encontró que el límite `ort.env.wasm.numThreads = 1` se configuraba desde la entrada genérica de ONNX Runtime mientras Fenshot carga `onnxruntime-web/wasm`. Se unificó la importación para configurar la misma instancia WASM usada por el reconocedor y se agregó una comprobación estática de regresión.
- Los errores de reajuste de la superficie ya intentan restaurar las dimensiones y la superficie anteriores. La sesión se detiene solo si el cambio falla y Android tampoco permite restaurar la superficie, porque en ese estado no hay una fuente válida para seguir capturando. Aun así, debe validarse cambiando de orientación/tamaño en el dispositivo.
- El overlay se detiene si Android revoca el permiso o falla la creación/actualización de su ventana. Es razonable para problemas de permiso reales, pero no debe confundirse con una lectura incierta.
- El motor usa `fr.axl-lvy:stockfish-multiplatform-lite:0.1.0`, que el proyecto de esa librería describe como Stockfish 18 con la red NNUE pequeña, y se configura con 1 hilo, hash de 32 MB y 1,5 s por búsqueda. Es una configuración orientada a tamaño/latencia, no la máxima calidad disponible: el proyecto de Stockfish ya publicó Stockfish 19, y la librería completa utiliza redes grandes y pequeñas. No cambié el motor en esta fase para no mezclar una migración de motor con la corrección de estabilidad; queda como mejora medible y separada.

### Positivo — validación y seguimiento de posiciones

- La posición se valida estructuralmente y se pasa por `chess.js`; la transición se acepta solo si concuerda con una o dos jugadas legales desde la posición anterior.
- Las lecturas de confianza media requieren consenso temporal; las lecturas muy bajas o con reyes mal contados se rechazan.
- Se descartan resultados del motor que ya quedaron obsoletos mediante IDs de búsqueda y se vuelve a comprobar el ID dentro del callback principal justo antes de publicar la recomendación. Si una búsqueda vigente falla, la FEN se libera para que el siguiente fotograma estable vuelva a intentarla.

## Qué demuestran y qué no demuestran las pruebas

Las pruebas unitarias del seguimiento de posiciones pueden demostrar comportamiento de transición para sus casos cubiertos; no prueban que WebView, MediaProjection, la app Chess.com de Play Store y Stockfish funcionen de extremo a extremo en el teléfono. La compilación de CI tampoco prueba la exactitud visual real.

Para una medida estadística defendible se necesita un corpus de capturas de Chess.com móvil con FEN de referencia, temas de tablero variados, partidas de ambos colores y estados de animación. Ese corpus y la prueba de extremo a extremo en el Redmi 14C todavía no están disponibles, así que no hay una tasa medida de errores visuales para este dispositivo. Se deben medir: FEN exacto de 64 casillas, tasa de falsas aceptaciones, orientación, sincronización de turno, latencia p50/p95, consumo de memoria y cierres inesperados. Como referencia estadística, 0 fallos en N pruebas independientes solo permite una cota aproximada del 95% de (3/N); por ejemplo, hacen falta alrededor de 300 casos sin fallo para situar esa cota cerca del 1%. Eso no garantiza que casos no representados en el conjunto funcionen igual.

## Límite de fuerza ajedrecística

No hay una fórmula que convierta “1,5 segundos de Stockfish” en Elo garantizado. El motor puede producir análisis muy fuertes; la aplicación solo recomendará una buena jugada si la posición, el turno, los derechos legales y la salida del motor son correctos. No se debe prometer Elo superior a gran maestro sin una evaluación empírica definida, y ningún resultado de prueba puede garantizar una puntuación futura en todas las partidas.
