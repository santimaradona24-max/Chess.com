# Territorio después de perder una torre: límite comprobado del simulador

La arena y el casco de la torre no son adornos. En una repetición pública
de Arena 1 con el mismo mazo de ocho, el Gigante azul se **despliega en el
lado rival** con la Princesa derecha rival derribada. A 32.312 s de video,
esa zona estaba vacía, el Gigante de 5 estaba levantado en el slot 4 y
había 9 de elixir. A 32.437 s, el slot cambia a Mini P.E.K.K.A., el
elixir visible cae a 4 y aparece un Gigante azul nivel 4 con reloj de
despliegue alrededor de (202,392). El agua empieza cerca de y=452 y los
puentes mantienen el mismo registro, así que no es un Gigante caminando
por el puente. Había otro Gigante, rojo y nivel 3, cerca del puente
derecho: no se mezclaron sus dos placas. La torre rival izquierda seguía
en pie. Coordenadas visuales en 384×854, no coordenadas de toque.

La [ficha](starter-tower-pocket-evidence.json) fija fuente y hash. Es
un testigo de que existe **al menos una** colocación de tropa normal
que cruza la restricción de mitad propia en ese estado. No certifica toda
la nueva zona, el caso con la torre contraria todavía en pie ni el parche
de diciembre. No se mete en la app.

Repetí la comprobación desde el otro lado: **1.482.264 consultas** al
motor abierto usado antes, 173 entradas, 612 centros, ambos equipos,
siete disposiciones de las Princesas. El Gigante tiene 242 centros por
lado en el estado intacto del modelo, y **ninguno nuevo** cuando cae
una o las dos Princesas enemigas. Si cae una propia, abre 9 centros
de huella de torre, todos en la mitad que ya admitía. Quitar una torre
enemiga libera los radios que solapaban algunos Mineros y otros
despliegues que ya ignoraban la mitad, pero **ninguna colocación más
allá del río** de una tropa común. Ni siquiera sembrar una defensa previa
del modelo en otro punto repara la regla: el código fija la mitad antes
de mirar qué princesa sigue viva.

Consecuencia para Arena: **no usar la máscara del simulador después de
caer una torre**. Medir la zona en Clash para el lado, el estado de ambas
Princesas, la forma de la carta y el modo, o abstenerse. Distinguir
observaciones de territorios y detección de casco: un techo puesto en
duda por explosiones no significa que la torre cayó.

El archivo `tower_state_masks.cpp` genera la tabla con el simulador
`ec28641b`. Son consultas nominales, no 1.482.264 jugadas, y no incluyen
contexto de Espejo ni compra. Dos ejecuciones dieron un TSV idéntico.
Los videos y el fotograma no se publican con estos datos.
