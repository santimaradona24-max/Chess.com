# Defensa inicial ante una segunda jugada tardía

Probé un ejemplo de una mano vista en las grabaciones, con un Caballero
rival inicial y una segunda acción opcional. En cada par, la rama de jugar y
la de esperar reciben la misma segunda jugada, a la misma hora y posición.
No se predice que esa sea la acción real del rival. Puntos y ticks corresponden
al simulador fijado; ni el nivel exacto del Redmi ni la casilla del juego se
pueden deducir de esto.

- **46.656 pares emparejados y comprobados, 48 combinaciones agregadas**.
  Cada carta azul se pagó realmente en la simulación. Donde hubo respuesta
  roja, ambas ramas pagaron exactamente esa carta. No hubo intentos
  descartados. Se variaron los dos carriles, dos configuraciones de torre,
  tres poses del Caballero por eje, tres tiempos por jugador y la casilla.
- **Esbirros cerca del río:** sin una segunda acción, **882 de 972** casos
  terminaron sin daño. Con Flechas tardías quedaron **326 de 972**, y con
  Bola de Fuego tardía, **289 de 972**. Estas son ráfagas en la posición
  programada, no un rival que apunta adaptativamente. Evitar daño no es
  equivalente a matar al atacante ni a ganar la batalla.
- **Mini P.E.K.K.A. cerca del río:** **972 de 972** sin daño contra un
  Caballero solo; **0 de 972** cuando llegaron Esbirros, **260 de 972** con
  Mosquetera, y ninguno cuando el Gigante apareció por el otro carril.
  El otro carril cambia el problema aunque se reconozca bien al Caballero.
- **Gigante:** en 972 de 972 frente al Caballero solo, la torre no recibió
  daño en el horizonte, pero el enemigo no quedó eliminado en ninguno.
  Es engañoso elegirlo solo por ese número.
- **Mosquetera cerca del río contra Esbirros tardíos:** en 12 casos el daño
  recibido fue mayor que al esperar. El peor empeoró por 48 puntos de vida
  en este modelo. El motor no debe concluir una defensa mirando solo el
  costo o un cambio de color por carril.

No se introduce una regla en Arena. La misma duración y las mismas
estadísticas del simulador no implican que el parche de diciembre mantenga
esas relaciones. La muestra ignora respuestas posteriores y otras cartas.

Reproducir tras `fetch_pinned_simulator.py`:

```sh
g++ -std=c++20 -O2 -I sim/include/core -I sim/include/entities -I sim/include/rendering starter_delayed_response.cpp -o /tmp/arena-delayed
/tmp/arena-delayed > starter-delayed-response.tsv
```

Dos ejecuciones dieron el mismo TSV, con 48 filas de datos y SHA-256
`035f7665b64fabc3ea341559bd00ea93794e83c75f1ef057cb4ed88578853d93`.
