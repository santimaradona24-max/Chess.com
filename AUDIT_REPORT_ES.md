# Informe de auditoría — Chess Vision Native Lab

**Versión revisada:** `0.2.0-dev`  
**Fecha:** 19 de octubre de 2026  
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

## 4. Validaciones ejecutadas en este entorno

- **Auditoría estática:** 57 comprobaciones superadas.
- **Sintaxis JavaScript (`node --check`):** superada en los cuatro archivos revisados.
- **Manifiesto Android XML:** parseado correctamente.
- **Suite `npm test`:** no ejecutable aquí porque faltan las dependencias y la descarga npm no está disponible en este entorno.
- **Compilación Android:** no ejecutada; el entorno no tiene Android SDK ni una distribución de Gradle instalada y no puede descargarlas.
- **Prueba física:** pendiente en Redmi 14C / HyperOS. Debe comprobar orientación, ventana flotante, consentimiento de captura, latencia, memoria/temperatura y recuperación tras suspender la aplicación.

Por ello no se declara la app compilada, probada en dispositivo ni lista para producción todavía. La primera compilación verificable está preparada para GitHub Actions.

## 5. Limitaciones técnicas que siguen abiertas

- El muestreo objetivo ronda 2,2 fotogramas por segundo antes de la limitación por carga; la latencia de extremo a extremo debe medirse en el teléfono. Al ocultarse la app compartida en Android 14+, la sesión invalida el análisis actual y espera su reaparición.
- Un tablero aislado no revela el historial de enroque, captura al paso, repetición o contador de medios movimientos. Al empezar a mitad de partida se usan derechos conservadores y puede requerirse resincronización; un PGN/historial completo sería la fuente correcta si se necesita recuperar esa información.
- La orientación inferida por peones no es infalible en posiciones editadas o finales sin peones.
- Los anuncios del sistema, ventanas protegidas, aplicaciones que excluyen contenido de captura y las políticas del fabricante pueden ocultar la superposición o limitar el contenido capturado.
- Las dependencias principales no son reemplazables sin trabajo: Stockfish es GPL-3.0 y exige conservar los avisos y cumplir las obligaciones de código fuente al distribuir el binario.

## 6. Publicación en GitHub

El conector de GitHub utilizado durante esta sesión permite leer y escribir contenido en repositorios existentes, pero no expone una operación para crear un repositorio nuevo. Para no mezclar este proyecto con `Feliz-cumplea-os-`, no se publicó allí. Se incluye `tools/publish_to_github.sh` como alternativa de un solo comando desde un equipo con Git, GitHub CLI (`gh`) autenticada y Node/Android disponibles solo si se desea compilar localmente; al subir el repositorio nuevo, GitHub Actions genera el APK automáticamente.
