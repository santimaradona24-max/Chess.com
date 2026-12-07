# Lectura de mano: qué se reconoció y qué se perdió

Es una comparación de la lectura nativa con el arte de la **mano propia** de las grabaciones existentes, no un ensayo de las ocho cartas jugadas. Los intervalos y cuadros son correlacionados. Se excluyeron pantalla sin registro, navegación encima y selección en curso. La lectura independiente exige tanto arte como número del coste; la lectura de mano completa permite que el arte se reconozca sin afirmar que el número se leyó.

| Tramo | Cartas propias visibles en los puntos inspeccionados | Lectura independiente de arte y coste |
|---|---|---|
| A, 57,293 y 57,453 s | Flechas y Esbirros; Bola de Fuego y Mini sin elixir suficiente | Coinciden Flechas 3 y Esbirros 3 en esos dos cuadros; no se añadió una defensa que gaste 4 con elixir 3. |
| B | Esbirros, Gigante, Mini P.E.K.K.A., Mosquetera | Esbirros 32/35; los otros tres 35/35. No cuenta como captura activa de Arena. |
| C | Mini P.E.K.K.A., Caballero, Esbirros, Bola de Fuego | Mini y Bola de Fuego 76/76; Caballero 46/76; Esbirros 56/76. En cuadros con faltantes se veía el arte y la mano completa lo reconocía; faltó el número que pide la lectura independiente. |

No hay una referencia propia de Arqueras en partida en estos tramos. Ver siete cartas o encontrar el coste no completa la validación táctica: faltan ventanas de acción, rivales, casillas, ciclo de mano y cambios de elixir. **En las pérdidas reproducidas con arte estable no conviene tocar el aro para “arreglarlo”: parte del fallo ocurre antes de dibujar.** Un coste no leído tampoco es un coste distinto, pero si el modo cambia o el coste visible contradice el esperado no debe renovarse una recomendación.

## Lectura única, fuera de distribución

El prototipo `hand-read-lab/` entrega las mismas tres lecturas usando una sola pasada de arte y una de coste por carta. Antes se repetía la de arte hasta tres veces por posición. Probé el cambio sin cambiar umbrales, sin saltar el número y sin asumir que una carta de igual coste es la misma. Los 191 cuadros exportados produjeron exactamente las mismas filas que la versión anterior. No se cambió el lector de producción.

## Contraste del número, sin cambiar producción

Probé siete umbrales de brillo con el mismo clasificador y el mismo margen, sobre los mismos cuadros, sin reconocer cartas por coste solamente. En el tramo C, bajar del umbral actual 170 a 165 recuperó **13 de 50** lecturas numéricas ausentes; 155 recuperó **44**; 145 recuperó **50**. En B esos tres valores recuperaron 1 de 3. Entre B y C no salió un coste distinto al esperado en la comparación. Pero en A, cuando la mano se arrastraba, el sistema tapaba el juego o el elixir era desconocido, los umbrales 145/155/165 produjeron **70/1/0** lecturas nuevas de dígitos antes rechazados. No deben convertirse en propuestas sólo porque el valor sea plausible. Con tan pocas escenas, no moví el umbral general ni relajé el elixir. El próximo contraste debe utilizar otras cartas y un bloque ciego con indicadores y pantallas superpuestos.
