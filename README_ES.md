# Chess Vision Native Lab — Android prototype

**Estado:** prototipo de laboratorio v0.2.0-dev. La prioridad de esta iteración es la lectura continua y autorizada de la pantalla, el reconocimiento local del tablero y la estabilidad de la superposición.

## Qué hace la arquitectura

1. **Captura en directo:** `ScreenCaptureService` usa `MediaProjection` + `VirtualDisplay` + `ImageReader`. No pide archivos ni capturas manuales. Recibe fotogramas, descarta los antiguos cuando el procesador está ocupado, escala el frame y lo pasa en memoria al reconocedor. El intervalo de muestreo objetivo es de unos 450 ms; el ritmo real depende de cuánto tarde el reconocimiento y del rendimiento del teléfono.
2. **Reconocimiento local:** `@scoriiu/fenshot` localiza el tablero y clasifica las casillas con el modelo ONNX empaquetado en el APK mediante `onnxruntime-web` en un WebView local. No hay subida de imágenes ni llamada a un servidor de reconocimiento.
3. **Validación del estado:** se exigen lecturas fiables y concordantes antes de actualizar la posición. `PositionTracker` solo acepta cambios reconstruibles a partir de movimientos legales de uno o dos medios movimientos; si pierde sincronización, pide confirmación y no inventa una jugada.
4. **Motor local:** `stockfish-multiplatform-lite` ejecuta Stockfish en el dispositivo. Los análisis se asocian a un identificador de posición; las búsquedas obsoletas se detienen o sus resultados se descartan.
5. **Interfaz flotante:** `FloatingOverlayService` presenta una burbuja movible y un panel independiente de la captura. El usuario puede detener la sesión desde la aplicación o la notificación persistente.

## Compilar el APK con GitHub Actions

El flujo `.github/workflows/build-apk.yml` ejecuta una auditoría estática independiente de red, comprueba la sintaxis JavaScript, instala Node, ejecuta las pruebas del reconciliador, empaqueta el JS, el modelo ONNX y los binarios WASM locales, comprueba que estén presentes y luego compila `app-debug.apk`. El APK se publica como artefacto de la ejecución de Actions.

Para crear un repositorio separado en tu cuenta desde un ordenador con Git y GitHub CLI (`gh`) ya autenticada, extraé el ZIP y ejecutá desde la raíz del proyecto:

```bash
./tools/publish_to_github.sh chess-vision-native private
```

El script crea un repositorio **nuevo** privado, sube el código y dispara el flujo de Actions. No toca otros repositorios. Si ya existe un repo con ese nombre, GitHub CLI avisará y el script no lo sobrescribe. También podés crear el repo manualmente y subir estos archivos a `main`.

1. Abrí la pestaña **Actions → Build Chess Vision Lab APK**.
2. Esperá que el trabajo termine en verde. Si falla, abrí los logs del paso fallido; el APK no se considera válido si no existe el artefacto.
3. En la ejecución, descargá el artefacto `chess-vision-lab-debug-apk` y extraé `app-debug.apk`.

### Compilación local

Requisitos: JDK 17, Android SDK Platform 36, Build Tools 36.0.0, Gradle 8.13 y Node.js 22. Este ZIP no incluye el binario del Gradle Wrapper; GitHub Actions instala Gradle 8.13 de forma reproducible antes de compilar.

```bash
cd web-recognizer
npm install --no-audit --no-fund
npm test
npm run build
cd ..
gradle --no-daemon clean assembleDebug
```

El paso `npm run build` genera archivos ignorados por Git dentro de `app/src/main/assets/`: `chess-recognizer.js`, `models/chess-tiles-v2.onnx` y `ort/`. La app instalada desde un APK generado por Actions ya incluye esos recursos.

## Primera ejecución en Android

1. Instalá `app-debug.apk` y abrí **Chess Vision Lab**.
2. Concedé el permiso para mostrar sobre otras aplicaciones.
3. Tocá **Iniciar lectura de pantalla** y aprobá el diálogo de Android. En Android 14 o posterior, si aparece la opción, elegí compartir **una sola app y seleccioná Chess.com**: así el flujo recibe el tablero de esa app en vez de la interfaz completa. Si el selector de app no funciona bien en tu fabricante, probá compartir la pantalla completa y mantené la burbuja fuera del tablero.
4. Chess Vision toma muestras de pantalla de forma continua. No hay que sacar, seleccionar ni subir capturas manuales. En Android 14+, si la app elegida deja de estar visible, la lectura se pausa y se reanuda cuando vuelve a mostrarse.
5. Elegí el turno inicial correcto cuando comiences desde una posición ya empezada. Si una lectura es ambigua o se perdió el estado, el sistema lo indica y solicita resincronización.
6. Detené la sesión desde Chess Vision o desde la notificación persistente.

## Límites conocidos que no se deben ocultar

- **No es captura a la frecuencia de refresco completa.** Es una lectura continua muestreada. Si el modelo tarda más que el intervalo objetivo, se descartan frames; no se crea una cola infinita. En un teléfono de gama media hay que medir latencia, batería y temperatura de forma física.
- **Una imagen solo enseña la colocación actual de las piezas.** No revela por sí sola el historial de enroque, el contador de medio movimiento o una posible casilla de captura al paso. Para no inventar derechos históricos, una posición detectada a mitad de partida comienza con derechos de enroque desconocidos/desactivados. Eso puede exigir resincronización si el tablero ejecuta un enroque después de haber comenzado la lectura a mitad de partida. Seguir la lista de movimientos/PGN sería la mejora correcta para recuperar ese historial.
- La orientación se infiere por la posición media de los peones. En finales sin peones, tableros editados o posiciones inusuales puede ser indeterminada.
- Si el tablero está parcialmente tapado, hay una animación en curso, los colores de piezas son muy distintos o la confianza de alguna casilla es baja, se omite la lectura en vez de aceptar una posición dudosa.
- Android puede denegar/revocar la captura, detener un servicio, ocultar superposiciones o excluir contenido protegido. La app detecta estos estados cuando el sistema los comunica, pero no puede vencer políticas del SO ni las restricciones del fabricante.
- El sistema requiere permiso explícito para compartir pantalla y mantener una notificación de servicio. Los frames se procesan en memoria y no se guardan por defecto.

## Dependencias y licencias

Ver `THIRD_PARTY_NOTICES.md`. La distribución incorpora Stockfish bajo GPL-3.0; el repositorio debe conservar y ofrecer el código fuente y los avisos correspondientes. Fenshot está publicado bajo MIT. No se debe publicar un APK borrando sus avisos de licencia.

## Pruebas antes de declarar estable la app

El CI ejecuta pruebas del seguimiento de estado (movimientos legales, saltos de uno o dos medios movimientos, resincronización, enroque, captura al paso y promoción) y verifica la presencia de los recursos del reconocedor antes de compilar. Todavía falta una prueba instrumentada en dispositivo físico: permisos reales, WebView/WASM, superposición sobre distintas apps, selección de pantalla/app, ocultación y reaparición del contenido, rotación, suspensión/retorno y evaluación de uso de recursos. Hasta pasar esas pruebas, la versión es experimental.
