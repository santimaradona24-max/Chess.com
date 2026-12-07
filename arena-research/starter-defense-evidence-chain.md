# Defensa de Starter: hasta dónde llega una prueba real

Separé cinco preguntas que se estaban mezclando: si el tablero y la mano son
visibles, cuánto elixir y qué carta hay, qué rival cruza, qué casilla acepta
el juego y si Arena dibujó la indicación. Un sí en las primeras no responde
las otras. No hay un APK publicado a partir de este análisis.

## Mano, rival y movimiento, en el mismo fotograma

- Pasada pública offline: **3.413 muestras activas** en seis partidas
  RoyaleTV de Arena 1, con velocidad declarada 4× y un intervalo de video
  de 83 ms que corresponde a unos 333 ms de juego. Ubicación de placas
  de nivel: 3.147 lecturas, 82 apariencias tipo Caballero, y 44 pares
  avanzando con asociación única. La referencia excluye toda la partida
  evaluada. No se usó la mano rival para clasificar ni se llama a las
  lecturas «3.147 tropas distintas».
- Una revisión visual de los 12 grupos de pares detectó, al menos, un
  **Mini P.E.K.K.A. confundido durante su reloj de despliegue**. Un veto de
  reloj rojo alineado retuvo 37/44 pares y quitó ese agrupamiento y otro de
  especie dudosa. El veto se diseñó a partir de un caso visto: este corpus
  no constituye validación independiente de precisión. Hay que volver a
  medir con otros partidos y no identificar por el número del nivel.
- Muestras Redmi válidas: 66, 78 y 147 en las tres ventanas procesadas,
  porque se exige HUD, elixir al menos tres, sin selección ni tinte. Sólo
  la segunda aportó pares del Caballero cercano a puente izquierdo. Hubo
  cuatro coincidencias con reloj libre a 22.833, 22.917, 23.000 y 23.083 s.
  **Las dos últimas ya eran duplicados**: el entorno del actor no movió un
  solo píxel por encima del umbral en la muestra inmediata previa. Las dos
  primeras cambiaron 742 y 485 píxeles. Son dos cuadros de **un solo** episodio.
- En esos dos cuadros no duplicados, la app reconocía explícitamente elixir
  **10**, Esbirros (casilla de mano 1, coste visible 3), Gigante (2, 5),
  Mini P.E.K.K.A. (3, 4) y Mosquetera (4, 4). Fue una lectura directa usando
  el banco del APK de QA y el mismo fotograma, no un emparejamiento con el
  estado de otra partida. La imagen muestra un Caballero rojo nivel 1, antes
  de que el video se congele. No se vio que ese jugador ejecutara una defensa
  allí.

## Territorio, casilla y por qué no se dibuja todavía

- Otro registro Redmi sí contiene un despliegue manual de Esbirros. Entre
  57.667 y 58.333 s, nueve fotogramas mostraron el límite de tinte en y=368
  del campo normalizado; en 27 muestras sin selección, ninguno. Una selección
  anterior mostró el mismo límite en 10 de 13. El primer bloque verde bajo
  el puente no está en el territorio rojo; eso no prueba cada casilla del
  mapa ni que se pueda poner un edificio o un hechizo en el mismo centro.
- El indicador púrpura de coste del despliegue aparece en x≈79 y se eleva
  entre muestras (y≈371.3, 370.8, 367.1). Su centro no es el toque. El área
  bajo ese indicador cerca de (79,377) coincide con la zona tras el puente
  donde aparecieron los Esbirros; es un testigo histórico, distinto al
  momento de elixir 10.
- En el momento relevante de elixir 10 (22.833 s), **234 de 255** píxeles del
  parche (79,377) cambiaron por más de 45 unidades RGB sumadas respecto de
  la referencia tranquila del mismo clip. La fila siguiente (79,391) tuvo
  24 de 255, y otros parches quedaron estables, pero no se observó un
  despliegue en esas alternativas. Textura alterada no equivale a casilla
  ilegal; sí invalida declarar que está despejada con esta comprobación.
- A las 23.000 s empiezan las copias de la misma escena. El dibujo nativo
  verificado de apertura en un emulador no puede sustituir esta última
  prueba. **No hay todavía una defensa de Arena con casilla legal y aro
  observados en vivo en el Redmi.**

## Reproducir sin distribuir capturas

Usar `public-replays/temporal_knight_audit.py` con los SHA publicados en
`real-replay-witnesses.json`, las etiquetas existentes y los tiempos de los
sidecars de las mismas repeticiones en `public-replays/tv-active-timing.json`.
Los videos públicos guardados localmente pueden llamarse por el sufijo
horario (por ejemplo `170725.mp4`). Generar los rebotes de campo con el
`ForegroundBoardProbe` existente. `StarterDecisionInputs` es una lectura
anclada del HUD; toma el banco exacto `starter-deck-hand.bin.gz`, el
subdirectorio de bancos de Starter y el inicio en ms. Recibe RGBA
480×1093 a 12 Hz por stdin. `measure_starter_boundary.py` mide el límite
sobre copias normalizadas. No guardar imágenes de debug, videos o HUD en el
repositorio. Ninguno de estos auxiliares se incorpora a Arena.
