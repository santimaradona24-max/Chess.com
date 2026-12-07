# Auditoría de casillas al caer una torre, simulador sin conexión

Revisión: [ClashRoyaleAi ec28641b](https://github.com/itzik123/ClashRoyaleAi/tree/ec28641b59e08967dca6b9b8c86d10f2f391182e), rama de investigación separada del APK. Las coordenadas son del simulador y no se trasladan al juego real.

- 3.388.032 consultas exactas del motor simulado: las 173 entradas, 612 celdas, ambos equipos, izquierda/derecha/ambas princesas caídas y una Jaula colocada, con tablero intacto como control.
- La pérdida de una torre libera huella dentro del lado que antes ocupaba. No habilita ninguna casilla enemiga nueva para una tropa de despliegue normal, ni para Gigante Noble. La regla del simulador impone mitad propia independientemente de si las torres siguen vivas. El hueco tras derribar una torre sí existía en juego real según las [notas oficiales de abril de 2017](https://supercell.com/en/games/clashroyale/blog/release-notes/balance-changes-coming-3/), sin que esa fuente indique la coordenada o el tamaño actuales.
- Una Jaula en la escena del modelo restringe 831 combinaciones carta–casilla–equipo por cada lado. No afecta a los hechizos que se probaron. Hubo cero diferencias de reflejo entre equipos para los estados de pérdida. La simetría y el gran volumen de tests no detectan por sí solos reglas que el modelo no implementa.
- El modelo sirve para contrastar candidatos en un dominio verificado. Después de una torre caída, hacen falta observaciones reales separadas para la nueva zona de despliegue. Un rechazo del modelo en esa zona no cuenta como evidencia visual de que una casilla está prohibida.

Para reproducir: usar la revisión fijada por `fetch_pinned_simulator.py`, compilar `dynamic_tile_audit.cpp` con C++20 e incluir de esa revisión los directorios `include/`, `include/core/`, `include/entities/` e `include/rendering/`. TSV y sumario corresponden a esa ejecución.

Contraste de julio de 2026: `pocket-replay-witnesses.json` identifica tres despliegues auténticos aceptados en campo contrario tras caer una torre: Gigante azul, Gigante rojo y Mosquetera azul, en dos repeticiones con SHA-256 verificado. El gasto visible y el círculo de aparición permiten distinguirlos de una tropa previa que cruzó el puente. Son tres puntos observados, no una prueba de que toda la zona ni los mismos puntos en otro parche sigan habilitados.
