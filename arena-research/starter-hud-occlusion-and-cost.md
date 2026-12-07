# Elixir: interrupción por Android y coste de la lectura

## Qué tapa el número en el Redmi

En una grabación original, el jugador despliega Esbirros y aparece la interfaz
transitoria de Android de tres botones junto al cartel de volver a tocar para
salir. El botón izquierdo cubre precisamente el dígito de elixir. En t58.750 s
el lector reconoce **1**; en t59.000–61.250 s lo deja sin confirmar. No es un
caso comprobado de 0 elixir. En t61.500–62.000 s se ve **2** sin los botones,
pero el lector sigue devolviendo desconocido. Son dos fallos distintos:
oclusión real y número nítido que el lector no confirma. El interior de la
barra seguía rosa; no alcanza para inventar el número.

El [control local de tres botones](public-replays/navigation_probe.py)
contrasta regiones independientes para cuadrado, anillo y triángulo. Marcó
9 muestras con la navegación plenamente visible (t59.500–61.250 y
62.250); omitió los dos cuadros atenuados al entrar y no marcó ninguno de
los 167 restantes del corpus de 178 HUD. Cada ráfaga es un caso correlacionado
del mismo dispositivo, no una validación en otros temas, posiciones, DPI,
navegación por gestos u otras versiones de Xiaomi/Android. Este control quedó
**fuera** de la app; no usar silenciosamente como detector general.

## Optimización independiente

Comparé el código de lectura anterior de la rama privada `a0916b5` con los
mismos umbrales y entradas, ahora usando filas binarias compactas en `c09a3bf`.
Dio las mismas **3.042 salidas** al contrastar 178 HUD reales y 160 copias
perturbadas determinísticamente. Los datos reales aportaron 144 lecturas de
elixir y 515 costes reconocidos, además de entradas no reconocidas. Se cubren
elixir estricto, conservador y en ambas alturas; costes de los 4 slots y una
consulta de cartas pagables. Son lecturas coincidentes, no 3.042 juicios de
exactitud frente a etiquetas humanas.

Dos corridas de la JVM de escritorio, 5 repeticiones alternadas cada una,
redujeron la mediana del lote de 178 HUD de 373.6–413.8 ms a 22.0–22.6 ms.
Esto mide el bloque de glifos, no la app completa, su consumo, el juego, ni el
lag del Redmi. No se redujeron umbrales ni se aceptó elixir 0 sin evidencia.
El código nuevo agrega 182 verificaciones sintéticas a CI, incluyendo los
bordes del recorte y un banco dañado.

Para reproducir localmente: con las ramas exactas, copiar la versión anterior
como `SpendEvidenceLegacy.java` reemplazando únicamente el nombre del tipo;
compilar ambos archivos junto a `PlayerHud.java` y los auxiliares `HudDump` y
`SpendEquivalence` de `public-replays`. `HudDump` recibe fotogramas RGBA
480×1093/4 Hz en stdin, escribe HUD RGB local y emite índices para reproducir
`navigation_probe.py`. Luego ejecutar `SpendEquivalence <trusted-glyph-bank>
<local-hud.rgb> ...`. No introducir ni enviar los clips o salidas de píxeles
al repositorio. La validación del APK es exclusivamente por GitHub Actions.
