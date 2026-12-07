# Arena: resultado verificable de la auditoría

**No cambié Arena 10 ni publiqué el candidato 11.** Los ensayos de Android 12 y 14 pasaron, pero no acreditan lo que falta: que Arena, en el Redmi, sugiera la carta correcta ante una amenaza, marque la casilla y que el juego acepte esa colocación.

**Alcance del motor:** en la arena inicial el candidato sólo publica una apertura de Caballero. Los ensayos de defensa con Mini P.E.K.K.A. y Esbirros siguen fuera de la versión. Las pruebas positivas de defensa en otros escenarios de Android no cambian ese alcance.

## Candidato probado

[GitHub Actions: Android 12 y 14](https://github.com/santimaradona24-max/Chess.com/actions/runs/47774202633) pasó en las dos versiones sobre el código de la rama privada. El paquete de distribución se comprobó por separado, con firma temporal sólo dentro del emulador.

- **Aro:** se ve la apertura de Caballero en la casilla prevista. El contorno oscuro aumenta el contraste sin mover la marca; el toque pasa a la pantalla de juego de prueba y el aro se retira si la escena cambia.
- **Botón:** Iniciar y Detener se ven completos con texto al 200 % en Android 14. No cambian de lugar al iniciar, pausar o reanudar.
- **Portada y actualización:** se puede abrir el panel sin iniciar la captura. Pasaron el consentimiento cancelado/reintentado y una actualización de laboratorio por HTTPS, incluido el instalador nativo y la conservación de preferencias. No se cambió el canal real.
- **Paquete:** no lleva videos ni interfaz de diagnóstico ni el banco que producía la indicación trasera errónea. La versión 11 del ensayo no se distribuyó.

**Android 15:** [el ensayo adicional](https://github.com/santimaradona24-max/Chess.com/actions/runs/47779311512) también mostró la apertura de Caballero. Una comparación independiente de sus capturas (480×1093) contó 67 píxeles del marcador alrededor de (203,613) tanto al aparecer como antes de retirarse; no quedaron píxeles del marcador tras el cambio de escena. El paquete de ensayos de esa versión no quedó todo verde: el actualizador había abierto el consentimiento de Android para esa fuente y el flujo de prueba quedó detenido en esa pantalla. [El último reintento](https://github.com/santimaradona24-max/Chess.com/actions/runs/47781053512) volvió a pasar en 12 y 14 y a fallar en la confirmación del actualizador de Android 15. Esto no fue un ensayo físico en el Redmi.

## Cambios que salieron de tus grabaciones

1. **El aro trasero estaba entre dos filas.** No era sólo un problema de tamaño o color. Lo dejé fuera del candidato en vez de adivinar una de las filas. La prueba de laboratorio conserva el caso aislado. [Medición y comparación](starter-marker-grid.md).
2. **Mosquetera propia:** se ve una colocación manual, coste 4, elixir 7→3 y el hueco que luego ocupa Esbirros. La casilla frontal existe en esa escena. Eso no prueba que gastar una Mosquetera sola sea lo mejor. [Registro](starter-own-action.md).
3. **Esbirros propios:** se ven debajo del puente ← mientras tu Caballero y Mosquetera acompañan. La torre queda en 1400 en el tramo visible, pero la grabación se interrumpe antes de cerrar el enfrentamiento. En TV también se ve un lanzamiento por el otro puente, **no** en la casilla simétrica. No copié ni la posición ni la defensa al motor. [Registro](starter-air-interception.md).

## Defensa aislada y carga de lectura

- El [laboratorio Android por separado](https://github.com/santimaradona24-max/Chess.com/actions/runs/47780824287) no tiene captura, permiso de ventana flotante ni Internet. Sobre su propio tablero simulado mostró “Jugá Mini P.E.K.K.A.”, “Contra Caballero rival” y “Debajo del puente ←”. Se midieron los píxeles del aro centrados en (126,530) en el emulador; desaparecieron al vencer y no aparecieron en ocho controles negativos. También pasaron 5.654 casos sintéticos del motor de ensayo. Después estreché el marcador del mismo laboratorio: [el ensayo más estricto](https://github.com/santimaradona24-max/Chess.com/actions/runs/47781954438) capturó el trazo entero dentro de la casilla y su borrado, pero no terminó su suite porque el primer escenario negativo no respondió al toque de arranque. El ensayo anterior sí había completado los ocho negativos. Ninguno comprueba una pelea real.
- En tus videos, [la casilla de césped enfocada](geometria-casilla-inicial.md) mide x=89–109, y=384–398 en el tablero registrado y su centro es (99,391). No forcé esa posición en la app: reconocer los bordes no demuestra que el juego acepte colocar Mini P.E.K.K.A. ahí en esa defensa.
- La transformación experimental de la imagen del tablero bajó de 1,735 a 0,713 ms de CPU por recorte en el entorno de desarrollo. Permaneció idéntica byte a byte en 191 cuadros exportados y 64 sintéticos, y dio las mismas salidas del lector en las tres secuencias originales. [Ensayo aislado](projection-lab/). No es una medición de latencia en el Redmi.

- En la [auditoría de mano propia](lectura-mano-inicial.md), Caballero y Esbirros perdían a veces la lectura del número aun con arte reconocible. Ese corte ocurre antes del aro. Encontré referencias propias de siete cartas, no de Arqueras en estos tramos; eso tampoco verifica jugadas para las siete.

## Qué aporta el motor y qué todavía no

En 18.432 pares del simulador, agregar Esbirros podía salvar daño si el Caballero y la Mosquetera aliados estaban en **el otro carril**. Cuando ambos ya defendían el carril atacado y no había una segunda presión, esperar conservó la torre igual en el modelo. La propuesta no debería ser “jugá Esbirros” por reconocer una sola amenaza, ni “esperá” por ver dos aliados sin confirmar dónde están. [Resultados y código reproducible](starter-air-support-sensitivity.md).

El [catálogo de cobertura](card-coverage-audit.tsv) distingue 124 familias y 188 formas (115 base, 9 campeones, 46 evoluciones y 18 héroes). De esas formas, 76 tienen una fuente oficial enlazada y 112 sólo una entrada del simulador. Ninguna de las 188 quedó certificada por completo en combate y casillas. El [índice de Supercell](official-history/) contiene 485 artículos, 467 con texto estructurado leído y 18 sólo con metadatos. Un modificador de C.H.A.O.S no se usa como regla del juego normal. Una repetición con ambas manos visibles tampoco cuenta como partida en la que Arena acertó. [Control de repeticiones](starter-spectator-hud.md).

**Prueba pendiente:** conectar primero un ensayo de defensa de la arena inicial, separado de la distribución, y validar una sola jugada completa en el Redmi con ese ensayo: captura activa, carta y elixir verificados antes del toque, aro centrado y carta aceptada por el juego. No sirve mandar otra grabación de Arena 10 para verificar una versión que todavía no está en el teléfono.
