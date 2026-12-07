# Tiempo de lectura para una defensa: caso de la arena inicial

Reprocesé **151 cuadros**, esta vez usando las marcas de tiempo reales del
video, no un barrido de 12 Hz. El análisis de mano/elixir y el de tablero
se ejecutaron por separado: en los 136 cuadros que ambos registraron bien
coincidieron el SHA de origen y el CRC del campo normalizado. Hay 73 cuadros
con la misma carta propia pagable, forma de Caballero rival compatible,
torres propias reconocibles y textura local candidata; no son 73
observaciones independientes de ese Caballero.

Al recorrer todos los desfases enteros del cronómetro, **un barrido cada
300 ms con lectura de cámara cada 170 ms** encuentra apariencias en
170/170 desfases, pero **0/170** si además exige movimiento local reciente.
Muchos pares abarcan un cuadro que ya está repetido en la grabación.
Simular 178 ms conserva 0/178; a 195 ms, el barrido normal conserva sólo
25/195, y sus primeros candidatos llegan entre 22.923 y 22.934 s del clip.
El detector de cuerpo se ejecutó fuera de Arena y no se atribuye el corte
del video al teléfono, al juego o al proceso de captura.

## Alternativa acotada

Una vez que llega el primer cuadro con evidencia, permitir **una sola
lectura adicional**, entre 120 y 285 ms después de esa captura, y después
volver al ritmo normal. Si el worker aún no terminó, la escena cambió,
entró un cuadro ambiguo o la lectura normal ya está por salir, no
acumular más trabajo. El permiso no crea una jugada ni estira el plazo
de frescura. Se conserva una pausa entre episodios en la bifurcación JVM.

| Sondeo simulado | Resultado de la lectura adicional con worker de 25 ms |
|---|---|
| 170 ms | 158/170 desfases, de 22.780 a 22.934 s |
| 178 ms | 102/178 desfases, de 22.840 a 22.934 s |
| 195 ms | 42/195 desfases, de 22.723 a 22.769 s |
| 170 ms y worker de 220 ms | 0/170, fuera de la ventana |

Son **desfases dentro de un solo clip**, no porcentajes de partidas ni
latencia medida en el Redmi. Hay acuerdo exacto entre el replay Python
y la máquina de estados JVM en 30 combinaciones, con 5.430 escenarios de
desfase modelados. La prueba JVM añade 30 casos de límites, época, ventana
consumida, ausencia de rearme con evidencia repetida y corte por visibilidad.
Cuando se congela artificialmente toda la secuencia, o se marca inválida la
lectura del HUD, las 30 combinaciones no solicitan lectura extra.

Estas pruebas no verifican que al usuario le llegue una recomendación para
esa defensa, que la casilla sea legal en esa partida o que el cambio
no impacte los FPS. No se modifica la captura continua en distribución.
El uso de una lectura extra requiere todavía demostrar la primera señal
independiente sobre más partidos y el coste en Android.

## Reproducir sin copiar una grabación

En `public-replays`, generar RGB y marcas de tiempo reales haciendo
coincidir el `showinfo` de FFmpeg con cada frame RGBA 480×1093 de ese
mismo stream, sin conversión a fps constante. `ForegroundNativeTimeProbe`
y `StarterNativeTimeInputs` se ejecutan por separado con el mismo stream y
su lista de milisegundos estrictamente creciente. Compilar ambos con las
clases anfitrionas indicadas en los oráculos anteriores. Pasar las salidas y
los dos perfiles a `replay_cadence_envelope.py`. `--timeline` produce sólo
el TSV temporal local que toma `FollowUpReplayParity.java`; no se sube
ese TSV, los cuadros RGB ni los bancos del jugador. El código de la
máquina de estados no está enlazado por el APK.

## Control: una placa sola adelanta el reloj, pero no siempre el acierto

Contrasté adelantar una única pasada por encontrar cualquier placa roja
plausible al sondear, sin tomar esa placa como identidad ni como una acción.
En la misma secuencia esto recupera 75 de 170 fases con sondeo de 170 ms
(donde el ritmo normal no encontraba pares frescos), pero con sondeo de
150 ms cae de 115 a 0, y con 195 ms de 25 a 0. El adelanto cambia la fase de
los análisis posteriores y puede gastar la única lectura extra demasiado
pronto. No implementar «cualquier mancha roja activa el modo rápido».
`measure-prefilter-cadence.py` reproduce la comparación sobre el TSV local.
Su variante tipificada que observa cada sondeo es sólo una cota optimista:
no mide ni justifica pasar el clasificador completo a todas las lecturas.
La propuesta real a evaluar sigue siendo una sola lectura adicional tras
la primera evidencia tipificada, no un modo rápido continuo.
