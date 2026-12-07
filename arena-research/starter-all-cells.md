# Ocho cartas y todas las coordenadas enteras contra diez campos hipotéticos

**Qué se corrió:** 18×34 centros, ocho cartas, diez estados iniciales y
ocho variantes por punto (ambos carriles, dos tiempos de respuesta y dos
fortalezas de torre). Cuatro cartas se fijaron por mano, con una acción
comprobada por muestra; esto no es un ensayo de combinaciones de varias
cartas. Ambos lados tienen elixir suficiente en este escenario. Un bloque
compara con esperar usando la misma amenaza preexistente y ningún nuevo
despliegue rojo. No se mueve al personaje ni se toca Clash Royale.

Hubo **391.680 intentos**, de los cuales 210.240 abonaron exactamente
el precio simulado, y 181.440 fueron rechazados por el predicado del
simulador antes de comprar. En este contorno con todas las torres
inicialmente en pie, cada tropa dio 242 de 612 centros pagables en
todas las variantes y cada uno de los dos hechizos dio 588. Estos son
conteos del motor abierto fijado; no son la cuadrícula legal de Supercell
ni las huellas de todas las cartas y modos.

**Qué cambia según cuán pronto se mire.** Con el Caballero solo, en
80 celdas un Gigante propio evitó daño en las ocho variantes a 120 ticks,
pero no al mirar 420 ticks. En el candidato de la segunda fila (4,14),
Gigante dio 8/8 sin daño al inicio y **0/8** al final; cuatro variantes
perdieron una torre. En ese mismo centro, Caballero, Esbirros y Mini
P.E.K.K.A. quedaron 8/8 sin daño, cada uno eliminando al Caballero
original. Eso tampoco los hace equivalentes: cambian el precio, el
contraataque y el segundo turno del rival.

| Amenaza en el escenario | Resultado estricto (todas las variantes protegen, limpian y mejoran frente a esperar) |
|---|---|
| Caballero solo | 111 centros para Mini P.E.K.K.A.; 93 Caballero; 51 Arqueras; 51 Mosquetera; 42 Esbirros |
| Gigante solo | 61 centros para Mini P.E.K.K.A.; ningún otro con el criterio estricto |
| Esbirros solos | 51 Esbirros; 33 Arqueras o Mosquetera; 24 Flechas; 7 Bola de Fuego; 3 Gigante |
| Caballero con Esbirros, Caballero con Gigante por el lado opuesto, o Gigante con Mosquetera | Ninguna de las ocho cartas tuvo un centro que cumpliera el criterio estricto |

No se recomendará una carta universal ni se da por válida una casilla por
tener un resultado hipotético. En el Redmi no se observó todavía una
defensa propia con el aro en una celda aceptada. La cuadrícula de prueba
sirve para descartar simplificaciones y buscar casos controlados.

## Reproducción

Con el simulador fijado en `ec28641b` y sus dependencias:

```sh
g++ -std=c++20 -O2 -I sim/include/core -I sim/include/entities -I sim/include/rendering starter_all_cells.cpp -o /tmp/starter-cells
/tmp/starter-cells > /tmp/starter-cells.tsv
python reduce_starter_all_cells.py /tmp/starter-cells.tsv /tmp/starter-cells-summary.json
```

Las dos ejecuciones dieron TSV idéntico con 48.960 filas de resultados.
SHA-256: `fc63f777936a672c886e8000d1f56f937e0422b6b50f68264c24329522b44b08`.
El reporte JSON es agregado; el TSV se reproduce localmente y no contiene
capturas, identidades de jugadores ni datos de actualizaciones.
