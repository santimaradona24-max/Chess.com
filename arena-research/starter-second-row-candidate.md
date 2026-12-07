# Segundo lugar para ensayar en Starter, no una recomendación certificada

La primera zona cerca del puente izquierdo tenía 234/255 píxeles alterados
en el episodio con Caballero rival y elixir 10. Busqué una alternativa con
**más prueba que un centro simulado** y mantuve separado lo observado del
ensayo hipotético.

## Punto de partida en una partida real histórica

En la repartición pública de Arena 1 del 30 de julio, caso 170926 (SHA en
`real-replay-witnesses.json`), un Mini P.E.K.K.A. azul de nivel 4 aparece
por primera vez pasando de 12.083 s a 12.125 s de video. Va acompañado por el
reloj de despliegue y por la rotación de su slot; se había confirmado coste 4.
Hasta que sale el Mini, el reloj permanece cerca de (100,510) en 384×854
mientras luego el cuerpo se desplaza hacia la izquierda. El reloj **no** es el
dedo ni los pies del personaje. La torre propia izquierda ya había recibido
daño frente al Gigante y había otras tropas: este testigo prueba una acción
humana real, no una defensa óptima.

La transformación de fondos fijos proyecta aproximadamente ese reloj a
(100.87,393.69) en mundo del Redmi, en la vecindad de la segunda fila propia
tras el puente, no la primera. Para una futura prueba local, el centro
visual candidato aproximado es (101,391). El `ViewportReplayProbe` confirmó
encuadre completo 720×1640 en tres muestras; el centro calculado con el
código de proyección es (190.31,796.60) de la **grabación**, no de otro DPI
ni una orden de introducir coordenadas. En ambas muestras no duplicadas
22.833 y 22.917, ni este centro ni (101,394) tenían un píxel del parche
17×15 que excediera 45 unidades de diferencia RGB respecto de la referencia
tranquila del mismo dispositivo. Sin embargo, nadie desplegó una carta allí
en ese episodio. El juego actual y la pantalla física aún deben confirmarlo.

## Comparación táctica condicionada

Usando la revisión fija del simulador y la celda análoga del **modelo**
columna 4, fila 14 (no sustituto de la cámara ni de la geometría del juego),
se ejecutaron 23.328 comparaciones con y sin la jugada, variando dos lados,
dos torres, el acercamiento del Caballero, dos tiempos de despliegue con
tres muestras cada uno y desplazamiento lateral. Se liquidó el coste
exacto de cada carta en cada rama aplicable.

- Mini P.E.K.K.A.: 972/972 sin daño frente al Caballero solo, al Caballero
  con Flechas tardías o con Bola de Fuego tardía en esa prueba; 0/972 con
  Esbirros tardíos, 304/972 con Mosquetera tardía y 0/972 con Gigante por el
  otro carril. Una defensa aislada no se puede extender a otra amenaza.
- Esbirros: 894/972 frente al Caballero solo, 297/972 con Flechas tardías
  y 261/972 con Bola de Fuego tardía.
- Gigante: 972/972 aparentan no perder vida de torre frente al Caballero
  solo, pero el Caballero sigue activo en las 972. No es una defensa
  resuelta.
- El nivel de carta de la grabación y el del simulador son fuentes
  diferentes. Estas cifras no convierten el resultado futuro en garantía.

Reproducir con `starter_delayed_response.cpp --second-row` después de
compilar como en la prueba de respuestas tardías. `ViewportReplayProbe`
sólo verifica transformación y no modifica imágenes, genera toques, ni
superpone una indicación en el juego.

## Ensayo reproducible con todos los datos del mismo cuadro

`rehearse_starter_mini.py` sólo genera un veredicto de ensayo. Combina el
video original y el HUD exacto por SHA-256 del fotograma antes de escalar al
campo y por la huella de su zona registrada. No se vinculan dos trozos de
partida sólo porque ambos dicen `22.833`. Usa el movimiento de dos lecturas
y de la muestra previa inmediata, el techo de las dos torres, la carta Mini
P.E.K.K.A. en su propio slot y el coste 4 impreso. Los dos bancos de textura
admiten el candidato (101,391) en el sentido limitado de no detectar un
cambio: la torre que ocupa una zona prohibida también da un aparente cero
si uno ignora la geometría. Por eso esta comprobación no certifica casillas.

De 132 muestras: 54 no pasan la escena/HUD/recurso o estaban seleccionando,
74 no tienen un Caballero izquierdo con par único, dos son copias sin
movimiento adyacente y sólo dos, 22.833 y 22.917 s, reúnen las condiciones
para un **ensayo histórico** de Mini P.E.K.K.A. No se marcan como jugadas
verificadas ni se inyectan en la app. Al cambiar de forma independiente
la huella del cuadro, la huella del tablero, el coste impreso o el estado
de selección en esas dos entradas, las dos se rechazan en cada prueba.

Para reproducir, generar el par RGB/CSV con `ForegroundBoardProbe` y el
HUD con `StarterDecisionInputs` desde los mismos fotogramas. Dar a
`rehearse_starter_mini.py` el directorio de las repeticiones de referencia,
el nombre base del par RGB/CSV, el CSV propio y los dos bancos. La salida
indica qué evidencia faltó; no toca ni pinta sobre el juego.
