# Qué demuestra el modo de una partida, además de que el mapa coincide

En un fotograma se pueden reconocer **mapa, mano y elixir** sin que la persona esté jugando una 1v1 de Camino de Trofeos. Para certificar una defensa de Arena 1, la revisión debe enlazar: (1) la entrada con el panel normal de trofeos, (2) el comienzo de esa misma partida y (3) una mano propia utilizable, la captura activa y la casilla aceptada. No se puede reutilizar la evidencia de entrada después de cambiar de partida, de reproducción o de sesión de captura. Una captura con interfaz tapada u origen dudoso queda sin certificar.

## Revisión de registros

| Registro | Evidencia de modo | Lo que no verifica |
|---|---|---|
| Partida privada A | Consentimiento antiguo para compartir una app; luego botón de batalla en el panel de trofeos, búsqueda, presentación 1v1 y tablero con mano propia (aprox. 38–48 s). | El control de Arena no confirma que estuviera analizando en esa partida. No hay defensa certificada. |
| Partida privada B | Panel de trofeos y búsqueda durante el primer segundo; presentación y mano propia a 6–9 s. | El control decía **Iniciar** en el intervalo táctico estudiado. La observación de un rival no demuestra un fallo del motor en directo. |
| Partida privada C | Misma secuencia hasta aproximadamente 9 s. La grabación original muestra **Detener** durante el tramo quieto. | No demuestra que se hubiera pintado la apertura ni que el juego hubiera aceptado una carta en la casilla. |
| 15 repeticiones públicas de arenas bajas | En las 15 se ven las dos manos y los dos elixires en el segundo 10. El campo puede ser parecido o igual al del jugador. | Sirven para observar geometría, movimientos y contrajugadas. No demuestran que Arena leyó la mano y guio un toque en directo. |

En los tres registros privados, la escena y la progresión son compatibles con la arena inicial, pero las capturas examinadas no contienen un número cotejado para esa arena durante la partida. Ninguno se eleva a prueba de defensa en el teléfono. No se publican fotogramas, recortes ni identificadores de jugadores.

## Por qué no alcanza el parecido

- [Supercell: Camino de Trofeos](https://support.supercell.com/clash-royale/en/articles/trophy-road-5.html) y [Camino de Trofeos de Temporada](https://support.supercell.com/clash-royale/en/articles/seasonal-trophy-road-2-2.html) son progresiones distintas. Arena 1 de Temporada, por sí sola, no es el alcance de esta prueba, y ese modo puede aumentar el nivel de las cartas.
- [Supercell: Entrenamiento y práctica](https://support.supercell.com/clash-royale/en/articles/training-camp-practice-mode.html): Entrenamiento usa el mazo actual frente a un bot; Práctica copia el mazo y niveles de un rival anterior. Ambas rutas sirven en laboratorio con una etiqueta separada, no para certificar Camino de Trofeos.
- [Supercell: huecos de Evolución, Héroe y comodín](https://support.supercell.com/clash-royale/en/articles/cards-and-decks-6.html): se abren en las arenas 3, 5 y 10 respectivamente. [Evoluciones](https://support.supercell.com/clash-royale/en/articles/card-evolution-8.html) requiere además el hueco compatible y cumplir los ciclos.
- [Supercell: diciembre de 2026](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/): las bonificaciones descritas para C.H.A.O.S son modificadores de ese modo, no aumentos de la carta base.

`StarterMatchScope` implementa los criterios **para auditar** pruebas, no como clasificador visual ni como filtro instalado. Sus 153.611 casos son sintéticos; solo acepta el caso positivo completo y el límite temporal de comienzo. Los 29 casos de `StarterDefenseEvidenceGateTest` incluyen cruces de modo, partida, sesión y tiempo. Quitar cualquiera de las comprobaciones de formato especial, rival visible en el HUD o continuidad de partida hizo fallar los tests. Una colocación real sigue siendo indispensable.
