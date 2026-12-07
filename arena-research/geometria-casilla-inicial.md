# Una casilla del lado propio, medida por bordes de césped

Ensayo privado reproducible en `starter-seam-audit.py`. Consume el recorte registrado del tablero, no permite mover cartas y no se compila en Arena. Contrasta bordes mediante diferencias RGB adyacentes en ventanas acotadas, sin usar la posición de un rótulo, reloj o tropa como centro. Exige cuatro bordes separados, localizables y con contraste suficiente; escenas recortadas o que no registren el tablero se descartan.

| Fuente original | Cuadros del tablero registrados | Cuadros con bordes x 89–109, y 384–398 |
|---|---:|---:|
| C, tramo quieto con captura activa | 76 | 76 |
| B, tramo con Caballero rival, botón Iniciar | 35 | 35 |
| A, HUD tapado o mano en movimiento por tramos | 61 | 18 |

Los cuadros de una grabación son correlacionados: no equivalen a partidas distintas. En B, 22,923 s confirma ese rectángulo y que **el centro óptico es (99,391)** en el tablero normalizado, no (101,391), que es una coordenada de ensayo del lienzo sintético. Una marca centrada ahí con extensión máxima de ±8 x / ±5 y (incluyendo trazo) deja dos píxeles hacia cada borde. **Esto localiza una casilla; no demuestra que Mini P.E.K.K.A. pueda desplegarse ahí en la defensa real, ni confirma que desvíe al Caballero.** No transferir automáticamente al otro lado, a otro modo ni a otra cámara. En A no se reporta una nueva casilla a partir de máximos distintos.

Control sintético: un rectángulo conocido se localiza; uno con un borde tapado y tres referencias planas se abstienen. Ninguna imagen o hash de la grabación se sube al repositorio.

## Sensibilidad a la cadencia (ni captura activa ni marcador)

`starter-cadence-audit.py` reevalúa todas las fases para cada intervalo real de 167 a 583 ms, sin confundir cuadros correlacionados con casos independientes. Cambiar sólo un indicador de captura de B se usa como contrafactual: el origen permanece archivado y el suelo no habilitado. Si solo se mide diferencia entre los dos cuadros seleccionados, los seis intervalos llegan a examinar el suelo tres veces, aun en el tramo donde la imagen inmediata ya se repite. Exigir también movimiento en el cuadro anterior independiente produce **3, 2, 1, 0, 0, 0** evaluaciones de suelo a **167, 250, 334, 417, 500 y 583 ms**. A y C no producen una evaluación de suelo a ninguna cadencia y ninguna fuente logra pintar. No subir el vencimiento ni bajar esos filtros con base en una sola grabación. La medición siguiente debe registrar ambas cadencias y encadenar dos lecturas verdaderas sin arrastre ni competidor.
