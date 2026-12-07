# ¿Los Esbirros aportaban defensa o repetían la que ya estaba?

De la grabación original sabemos dónde el jugador lanzó los Esbirros y que el Caballero y la Mosquetera propios se acercaban por el mismo carril. No sabemos qué habría pasado si hubiera ahorrado elixires. Para separar esas dos preguntas comparé **jugar vs. esperar** en el [simulador abierto fijado a ec28641](https://github.com/itzik123/ClashRoyaleAi/tree/ec28641b59e08967dca6b9b8c86d10f2f391182e). No usa capturas en vivo, no acciona Clash y no se exporta al APK.

- 18.432 pares pagados a coste 3. Mismo estado inicial, carta rival, ubicación y tiempo por par. Dos ejecuciones dieron tablas idénticas.
- Cuatro escenas iniciales: sin aliados, Caballero propio en el carril atacado, Caballero + Mosquetera en ese carril, o esos dos en el carril contrario. Se variaron columna, fila, momento, fuerza de torre, elixir y sentido del tablero.
- Cada par pasa por 120, 240 y 480 **ticks del modelo**, no tiempo de una partida real. No sólo se compara la vida de las torres: también se cuenta qué amenazas seguían en el campo.

## Lo que cambia con el carril

| Situación | A 480 ticks |
|---|---|
| Rival solo, sin apoyo propio ni hechizo rival | Los Esbirros redujeron daño en 1.152/1.152 y dejaron 1.104/1.152 sin daño. |
| Caballero y Mosquetera propios ya en el mismo carril, sin otro ataque o con un hechizo guionado | En las tres ramas, ambas decisiones conservan las torres sin daño y eliminan la amenaza en 1.152/1.152. Gastar 3 no añade una defensa verificable en ese modelo. |
| Los dos aliados estaban en el otro carril, sin hechizo | Esperar no dejó ningún caso sin daño; con Esbirros, 1.104/1.152 sí. “Tenés dos aliados” es insuficiente: importa dónde están y si llegan a tiempo. |
| Aparece Gigante rival por el carril contrario, con los dos aliados concentrados en el primer carril | Ninguna rama deja todas las torres sin daño. Gastar salva algo de vida en 96/1.152, pero en 72/1.152 esperar deja el campo sin amenazas y gastar no. Un único indicador no resuelve la decisión. |

Las cartas y torres usan los valores y rutas del simulador archivado. Los hechizos guionados caen en el mismo punto en ambas ramas por control experimental, no porque un oponente real necesariamente mantuviera esa decisión. Las filas 14/15 son de ese tablero simulado; **no certifican casillas actuales** y no se copian como coordenadas de toque. El resultado sugiere comprobar primero si la defensa ya está cubierta en ese carril, no reemplazar la lectura del teléfono por un número del modelo.

Para repetir:

```sh
g++ -std=c++20 -O2 -I ruta/sim/include/core -I ruta/sim/include/entities \
  -I ruta/sim/include/rendering starter_air_support_sensitivity.cpp -o sim-air
./sim-air > resultados.tsv
```

Cada fila de la [tabla](starter-air-support-sensitivity.tsv) identifica apoyo 0–3 en ese orden, fila simulada y reacción rival. La ficción táctica se usa para descartar una regla demasiado amplia, no para garantizar qué pasará en el Redmi.
