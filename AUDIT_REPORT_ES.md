# Informe de auditoría — Chess Vision Native Lab

**Versión revisada:** `0.3.0-dev`  
**Fecha:** 20 de octubre de 2026  
**Alcance:** revisión estática de arquitectura, dependencias, flujo de captura, sincronización de posiciones y preparación de CI. No equivale a una compilación de Android ni a una prueba física.

## 1. Decisiones comparadas

| Componente | Alternativa revisada | Decisión | Razón y coste |
|---|---|---|---|
| Lectura del tablero | `scoriiu/fenshot` (MIT) frente a reescribir detección y clasificador en Kotlin | Reutilizar Fenshot dentro de un WebView local | Ya incluye localización del tablero, clasificador ONNX, orientación y confianza por casilla. El coste es mantener el runtime WASM/WebView y sus cabeceras de aislamiento. |
| Motor | Servicio remoto frente a motor nativo local | `fr.axl-lvy:stockfish-multiplatform-lite:0.1.0` (GPL-3.0) | Análisis local, sin enviar posiciones a un servidor y sin gestionar manualmente binarios nativos. Lite reduce tamaño frente a la variante completa; se deben cumplir las obligaciones de GPL al distribuir la aplicación. |
| Ventana flotante | Copiar una app de burbuja completa frente a mantener un servicio pequeño propio | Mantener `FloatingOverlayService`; usar `MAJ0XTN/floating-bubble-android` (MIT) como referencia de flujo/CI, sin copiar su implementación | La interfaz, los mensajes y los estados quedan ligados a las necesidades de Chess Vision. |
| Captura | Importación de imagen frente a `MediaProjection` | Flujo continuo de `MediaProjection` + `VirtualDisplay` + `ImageReader` | Cumple el requisito móvil: no requiere sacar ni subir capturas manualmente. El sistema exige consentimiento visible y puede revocar o limitar la sesión. |

Fuentes de los proyectos revisados:

- Fenshot: <https://github.com/scoriiu/fenshot> y <https://github.com/scoriiu/fenshot/blob/main/LICENSE>.
- Stockfish Multiplatform: <https://github.com/Axl-Lvy/Stockfish-Multiplatform> y ficha del artefacto: <https://central.sonatype.com/artifact/fr.axl-lvy/stockfish-multiplatform>.
- Referencia de burbuja Android: <https://github.com/MAJ0XTN/floating-bubble-android>.
- Documentación oficial de creación de repositorios GitHub: <https://docs.github.com/en/rest/repos/repos>.

## 2. Defensas de corrección implementadas

1. La captura solo avanza cuando la imagen se adquirió con `acquireLatestImage`; cada `Image` se cierra en `finally`, los fotogramas viejos se descartan y se limita el procesamiento a un fotograma en vuelo.
2. Los fotogramas se reducen a un máximo de 1600 px y se codifican en memoria. El servicio no escribe imágenes de pantalla a disco.
3. No se confía en la detección por una sola lectura: se exige una posición plausible (un rey de cada color), confianza mínima de 0,70 y dos lecturas estables consecutivas.
4. El estado solo acepta transiciones que `chess.js` puede reconstruir como una o dos medias jugadas legales. Si no encaja, informa `resync-required` en vez de inventar el turno.
5. Los resultados de Stockfish llevan un identificador de petición. Una posición nueva o dudosa invalida el análisis anterior; la cola es `CONFLATED`, no crece indefinidamente.
6. La captura se inicia después de elevar el servicio a primer plano. El WebView confirma que el puente está cargado antes de aceptar fotogramas.
7. Se añadió un watchdog de 8 segundos para cortar una sesión atascada, callback identificado por fotograma, cierre del motor nativo y cancelación de corutinas al destruir el servicio.
8. Los recursos visuales (`.js`, modelo ONNX y WASM) se empaquetan dentro del APK desde dependencias fijadas; las peticiones de red ajenas al origen local se bloquean en el WebView.

## 3. Pruebas cubiertas por el proyecto

La suite Node cubre posición inicial, una jugada legal, recuperación tras dos medias jugadas, resincronización, enroque, captura al paso y promoción. CI también debe:

- Ejecutar `tools/audit_project.py`.
- Comprobar la sintaxis de los módulos JavaScript.
- Instalar y ejecutar las dependencias npm y las pruebas de seguimiento de posiciones.
- Empaquetar el modelo ONNX y el runtime WASM local.
- Compilar `assembleDebug` y publicar `app-debug.apk` como artefacto.

## 4. Hallazgos de la auditoría funcional y correcciones

1. **Flujo de inicio único:** la pantalla de inicio usa un solo botón para iniciar/detener la sesión. Si falta el permiso de superposición, el intento queda pendiente y se reanuda al volver de los ajustes.
2. **Entrega de control a Chess.com:** el usuario puede elegir Chess.com en el selector de captura de Android. En Android 14 y posteriores, la captura de una sola app puede traer la app elegida al frente en vez de volver visualmente a la app que abrió el selector. Ese cambio de app, por sí solo, no confirma un cierre inesperado; una caída real aún requiere evidencia del dispositivo. Documentación oficial: https://android-developers.googleblog.com/2024/03/enhanced-screen-sharing-capabilities-in-android-14.html
3. **Burbuja/panel:** se quitó el texto de tutorial; el panel se redujo para mostrar estado y análisis. La X contrae el panel sin finalizar captura, mientras que **Detener sesión** detiene ambos servicios.
4. **Errores de captura:** el arranque rechaza una `VirtualDisplay` nula; los fallos de reajuste liberan recursos y detienen el servicio, en vez de dejar una sesión aparentemente activa y atascada.
5. **Integridad de la posición:** se añadieron pruebas para observaciones idénticas, resincronización con turno manual y colocaciones sin reyes. La lógica mantiene la regla de no inventar movimientos legales ni derechos de enroque que no pueden extraerse de una captura aislada.

## 5. Validaciones ejecutadas en GitHub Actions

Ejecución verificable: https://github.com/santimaradona24-max/Chess.com/actions/runs/39362776755

- **Auditoría estática:** 67 comprobaciones superadas.
- **Sintaxis JavaScript:** superada en los cuatro módulos comprobados.
- **Suite `npm test`:** 10 pruebas aprobadas, 0 fallidas.
- **Recursos del reconocedor:** bundle JavaScript, modelo ONNX y ambos archivos WASM presentes y verificados.
- **Compilación Android:** `assembleDebug` completó con éxito.
- **Artefactos:** GitHub Actions subió el APK de depuración y el paquete de recursos del reconocedor.

**Límite de esta verificación:** esto comprueba el código, las pruebas automatizadas y la compilación en CI, no que la captura funcione sin fallos en el teléfono físico. No se ejecutó una sesión real en el Redmi 14C / HyperOS de la persona usuaria.

## 6. Limitaciones técnicas que siguen abiertas

- El muestreo objetivo ronda 2,2 fotogramas por segundo antes de la limitación por carga; la latencia de extremo a extremo debe medirse en el teléfono. Al ocultarse la app compartida en Android 14+, la sesión invalida el análisis actual y espera su reaparición.
- Un tablero aislado no revela el historial de enroque, captura al paso, repetición o contador de medios movimientos. Al empezar a mitad de partida se usan derechos conservadores y puede requerirse resincronización; un PGN/historial completo sería la fuente correcta si se necesita recuperar esa información.
- La orientación inferida por peones no es infalible en posiciones editadas o finales sin peones.
- Los anuncios del sistema, ventanas protegidas, aplicaciones que excluyen contenido de captura y las políticas del fabricante pueden ocultar la superposición o limitar el contenido capturado.
- Las dependencias principales no son reemplazables sin trabajo: Stockfish es GPL-3.0 y exige conservar los avisos y cumplir las obligaciones de código fuente al distribuir el binario.

## 7. Publicación en GitHub

El conector de GitHub utilizado durante esta sesión permite leer y escribir contenido en repositorios existentes, pero no expone una operación para crear un repositorio nuevo. Para no mezclar este proyecto con `Feliz-cumplea-os-`, no se publicó allí. Se incluye `tools/publish_to_github.sh` como alternativa de un solo comando desde un equipo con Git, GitHub CLI (`gh`) autenticada y Node/Android disponibles solo si se desea compilar localmente; al subir el repositorio nuevo, GitHub Actions genera el APK automáticamente.
