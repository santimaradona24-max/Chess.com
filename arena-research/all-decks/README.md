# Arena: motor para cualquier mazo, no sólo Starter

**Investigación, sin cambios en el APK ni en el actualizador.** No se certificó una casilla por el nombre de una carta ni se completó el motor general.

## Cuántos estados hay que comparar

De 8 cartas salen 28 pares, 56 tríos y 70 grupos de cuatro sin importar el orden. El generador también enumera las 255 selecciones no vacías de cualquier mazo de ocho familias y los 65.025 pares de selecciones entre dos mazos. No se consideran todas jugables: si no están en mano hace falta recorrer el ciclo y si el orden cambia el combate hay que ensayar secuencias separadas. Esto todavía no incluye elixir, variantes, posición, momento ni orden. La fotografía actual del catálogo interno es de **124 familias y 188 formas**, incluidas 46 evoluciones. No es una certificación del catálogo del juego.

El [generador](coverage.mjs) produce **35.344 cruces dirigidos** sobre esas 188 identidades, incluyendo espejos en los que ambos tienen la misma forma. Cada cruce se instancia en seis situaciones: abrir al tope de elixir, castigar un gasto rival, construir un ataque, defender, convertir una defensa en ataque y proteger una ventaja. Resultado: **212.064 casos iniciales**. De ellos, **179.574** tienen ambos identificadores en el simulador histórico (no implica precisión) y **32.490** necesitan al menos una correspondencia nueva. **Cero** se cuentan como simulados por aparecer aquí. Es una cuadrícula de entrada, no todos los estados de Clash.

## De qué se alimenta una ficha por forma

El [registro por carta](card-profiles.json) separa 188 fichas y enlaza procedencia y cruces como carta propia o enemiga. 26 tienen referencias en el inventario de reglas para la forma exacta; algunas referencias son históricas o de otro modo y están marcadas como tales. Las fichas no certifican todavía cómo jugar, contrarrestar o colocar una forma. Generador: [profiles.mjs](profiles.mjs).

1. **Cómo jugarla:** objetivo, aire/tierra, rango, movimiento, daño de área, despliegue, habilidades, tiempos, nivel y modo. La Evo y el Héroe tienen fichas distintas; las etiquetas históricas no rellenan valores actuales.
2. **Qué frena y qué la frena:** resultados direccionales, con y sin apoyo, torre/terreno, tiempos, coste neto y cambios de objetivo. La ficha debe devolver un intervalo y sus condiciones, no «X siempre vence a Y».
3. **Dónde jugarla:** barrer casillas legales para la forma, el territorio real y el estado de las torres. En el simulador barrer el foco de la interacción más un margen: centro, las dos direcciones de una casilla en x/y, ambas mitades, distintos tiempos. Registrar coordenada de juego separada de la traducción a pantalla. No transferir automáticamente una casilla de un carril al otro.
4. **Cómo sacarle ventaja:** valorar golpes evitados y logrados, supervivientes, elixir efectivo tras la jugada, ciclo de ambos y amenaza del otro carril. Guardar la peor respuesta razonable además de la ventaja promedio. Mostrar la jugada como vigente sólo con carta, recursos, tablero y tiempo comprobados. No revelar información oculta del simulador al decidir: probar distintas hipótesis plausibles de mano, ciclo y elixir rival.

## Primeros cruces concretos

Leí el [registro de conformidad de crforge](https://github.com/voonhous/crforge/blob/81c05ce30c02180c3a03234ce6f77a3ea40e15cd/conformance/reference-expectations/17.456.261209.json): contiene 1.185 resultados esperados (no los volví a ejecutar). Construí [15 ensayos concretos](reference-cases.json) verificados contra ese registro, con pregunta, forma propia y rival, y sin resultados o coordenadas inventados. Entre ellos, Cañón contra Montapuercos por desvío, Mago contra presión mixta, Bola de Fuego con y sin respuesta de Monje y la diferencia entre Cañón normal y Evo. Un nombre de prueba no certifica un counter ni un resultado nuevo. El [simulador está versionado](https://github.com/voonhous/crforge/blob/81c05ce30c02180c3a03234ce6f77a3ea40e15cd/docs/compatibility.md); comparar versión exacta y configuración de nivel, no mezclar con la simulación histórica de Arena ni tratar compatibilidad como cobertura del juego entero.

[Supercell: Evoluciones](https://support.supercell.com/clash-royale/en/articles/card-evolution-8.html), [Héroes](https://support.supercell.com/clash-royale/en/articles/heroes-4.html), [diciembre 2026](https://support.supercell.com/clash-royale/en/articles/whats-new-december-2026.html) y [temporada de diciembre](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/). Ejemplo real de por qué no basta un ataque automático: el Rey Bárbaro acumula furia con cartas que juega su oponente; ciclar sin pensar puede beneficiar al rival. Otra: la Reina Arquera Evo no se trata como Arqueras Evo ni como la Reina base. Las reglas de C.H.A.O.S de esa página quedan fuera del modo estándar.

## Control con una partida registrada de otro mazo

Inspeccioné el [ejemplo real anonimizado](https://github.com/voonhous/crforge/blob/81c05ce30c02180c3a03234ce6f77a3ea40e15cd/examples/17.456.261209/battles/real_ladder/scenario.json) y el [control de juego por guion](https://github.com/voonhous/crforge/blob/81c05ce30c02180c3a03234ce6f77a3ea40e15cd/examples/17.456.261209/battles/scripted_ladder/scenario.json). El primero registra 18 órdenes de colocación, 12 identificadores jugados de 16 presentes y cinco cruces carta/lado con más de una posición elegida. El segundo registra 32 órdenes de colocación y tres órdenes sin casilla; sirve para que una habilidad no se confunda con una carta a desplegar. En ambos, el desfase registrado entre orden y ejecución planificada es de 20 pasos. La partida real tiene niveles 6–15, por lo que no vale para probar un resultado a niveles iguales. Esto demuestra variedad en las entradas observadas, no que esos puntos sean óptimos. No reemplacé una calibración de pantalla con coordenadas del archivo.

## Ataque calculado, no siempre esperar ni siempre gastar

El [prototipo de comparación](initiative.mjs) califica acciones y esperar sobre **las mismas** hipótesis rivales. Una acción gana si mejora la media y no excede el techo de pérdida frente a una respuesta plausible. No recibe una lista de counters fijos ni una mano rival completa. En el ensayo sintético elige abrir, presionar un gasto o jugar el otro carril cuando aportan valor; se abstiene con candidato ilegal, mala respuesta posible o falta de datos. Pasaron ocho controles sintéticos. Falta conectar un simulador contrastado, medir las reglas de ventaja y su sensibilidad, y enfrentar esa política con dos referencias (sólo responder y atacar por defecto) en mazos reservados que no intervengan en el ajuste.

**Aceptación del motor:** superar ambos rivales de prueba en mazos y familias no usados al calibrar, sin subir el riesgo de perder torre, con informe por carril/tipo de carta y señales de cobertura incompleta. La prioridad no es ampliar un grupo de aperturas escritas a mano, sino hacer reproducible el recorrido carta → estado → alternativas → casilla.

## Otro cruce de fuente, sin congelar precios viejos

Contrasté las 115 formas base del catálogo con [el registro de RoyaleAPI fijado a una revisión](https://github.com/RoyaleAPI/cr-api-data/blob/d5461b0a59bff33c4da2fc845b07275b66b2d6ff/docs/json/cards.json). Hay 104 coincidencias exactas por nombre: 73 tropas, 18 hechizos y 13 edificios. Entre los casos con ambos números, la Cabaña de Duendes y Espejo discrepan entre la fuente histórica y el simulador viejo. Quedan marcadas en el [cruce](historical-catalog-crosscheck.tsv), no se elige un coste vigente por mayoría ni se trata a Espejo como un coste fijo.

La misma identidad histórica reconoce Tesla y Minero en la partida real: la misma Tesla de un lado tiene dos posiciones registradas distintas, al igual que el mismo Minero del otro lado. Son colocaciones observadas, no recomendaciones para tu pantalla ni prueba de que hayan sacado ventaja.
