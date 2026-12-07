# Investigación de Arena: cartas, evoluciones y casillas

Este trabajo vive **fuera de la app y de su APK**. Separa las reglas publicadas por Supercell, las observaciones de partidas reales y los resultados de un simulador. Una casilla legal en el simulador no equivale a una que el juego acepte en el Redmi.

[Resumen verificable de la auditoría: app, grabaciones y prueba pendiente](auditoria-verificada.md).

## Qué ya está comprobado

- **Fuentes:** 24 páginas del archivo en inglés presentaron 143 publicaciones, de octubre de 2023 a diciembre de 2026. Cuatro sitemaps oficiales contienen 450 publicaciones de Clash Royale en inglés; 213 URLs se seleccionaron para indexar mecánicas y balance; 213 respondieron tras reintentar seis errores de red, con fechas diciembre de 2016 a diciembre de 2026. La presencia de una URL o una palabra no comprueba una regla ni cierra las lagunas 2016–2023.
- **Mazo de ocho cartas:** `mechanics-baseline.json` separa costes observados, formas conocidas, fuentes históricas y restricciones por modo. «Base» en una lista de formas significa que esa forma está identificada, no que se haya probado la inexistencia de cualquier otra variante.
- **Simulador MIT:** [ClashRoyaleAi, revisión ec28641b](https://github.com/itzik123/ClashRoyaleAi/tree/ec28641b59e08967dca6b9b8c86d10f2f391182e). Exporté 173 entradas: 114 base, 41 evoluciones, 10 héroes y 8 campeones. Verifiqué 211.752 consultas carta-casilla-equipo en su tablero 18×34: cero diferencias al reflejar lados. No incluye varias novedades oficiales de noviembre y diciembre, como las evoluciones de Gigante, Espejo o Reina Arquera y el Rey Bárbaro. No es el catálogo vigente de Supercell.
- **Táctica offline:** 630.720 despliegues de pago confirmados por el simulador en 80 estados, con control de no jugar y sin modificar el estado original. Cinco familias: Caballero, Gigante, Globo, Gigante con Caballero próximo, Gigante y Globo en carriles opuestos. Comparación sobre una misma casilla atómica y misma demora con variación de carril, posición, vida enemiga y estadísticas de torres. Las torres de menor vida son un escenario de sensibilidad, no datos oficiales del modo Starter. `tactic-sweep-results.txt` contiene coordenadas **del modelo**.
- **Redmi:** tres capturas originales estiman la baldosa Starter en unos 20–20,5 × 15 píxeles del mundo normalizado. Esto sirve para dibujar un contorno, no para decidir si está permitido desplegar en esa baldosa. La grabación 187757 no verificó una defensa seleccionada por Arena.

- **Formas con referencia oficial:** 64 entradas de variantes normalizadas (46 evoluciones, 17 héroes y un campeón agregado de diciembre), a partir de secciones de 84 publicaciones oficiales. No significa que sea el inventario completo de todas las formas vigentes. `official-forms-summary.tsv`.
- **Robustez cerca de casillas:** 1.681.920 despliegues simulados con incertidumbre de un paso de casilla y dos ticks. La mejor casilla simulada cambió al dejar de admitir bordes sin margen. No usar estas coordenadas directamente en el juego.
- **Repeticiones públicas reales:** tres combates completos de Arena 1 con las ocho cartas exactas de un lado (en uno, en ambos lados). `real-replay-witnesses.json` contiene enlaces, hashes y una defensa observada con Mini contra Gigante, que redujo la amenaza pero recibió daño; no fue consejo de Arena ni prueba de una casilla óptima. Requiere leer siempre las dos escalas de tiempo del replay.

- **Contra el catálogo simulado:** 4.225.824 ensayos pagados sobre 148 actores/formas; no certificar estadísticas ni celdas reales. Ver [barrido](roster-defense-sweep.md), [sensibilidad de una defensa](starter-counter-sensitivity.md) y [hechizos y Espejo](spell-geometry-audit.md).
- **Puente y despliegues observados:** [comparación de señales simultáneas](bridge-motion-research.md) y [cinco acciones reales](starter-defense-play-witnesses.md), con sus límites. No mezclarlas con pruebas físicas del aro.

- **Control negativo de terreno:** [comparación temporal en el Redmi](starter-temporal-ground.md). Detectó falsos avisos en 64 de 96 fotogramas con referencia limpia de un tablero vacío. El brazo experimental no se incorporó a la app.
- **Geometría comparada:** [registro entre RoyaleTV y el Redmi](starter-view-transfer.md), con control independiente por torres; no es una prueba de toque o casilla legal.
- **Reglas con alcance explícito:** [cruce de 188 identidades y formas](card-coverage-audit.md), con 83 reglas fechadas y verificación de la tabla versionada.

- **Réplicas tardías:** [46.656 pares controlados](starter-delayed-response.md) muestran cómo cambia una defensa si aparece otra jugada después del Caballero.

- **Las ocho cartas base del mazo:** [jugadas humanas observadas](starter-eight-replay-witnesses.json) en dos repeticiones auténticas de Arena 1. No fueron indicaciones de Arena ni pruebas de casilla óptima.

- **HUD y elixir:** [una oclusión real de Android y la optimización comprobada](starter-hud-occlusion-and-cost.md), con pruebas de equivalencia y un detector experimental fuera de la app.

- **Cadena de evidencia de defensa:** [misma mano, amenaza y elixir en muestras reales](starter-defense-evidence-chain.md); separa copias de cuadros y registra por qué ninguna casilla está certificada para esa defensa.

- **Siguiente casilla para ensayar:** [testigo histórico, comparación con la grabación y 23.328 pares de modelo](starter-second-row-candidate.md). El punto todavía requiere aceptación en vivo.

- **Clasificador rival en casos no usados para ajuste:** [nueve repeticiones nuevas y estado de torres](starter-knight-new-holdout.md). Un falso Caballero en otra arena impide ampliar el alcance.

- **Forma del aro:** [huella medida en capturas compuestas de Android](starter-ring-render-verification.md), separada de la primera defensa aún no confirmada en el teléfono.

- **Ensayos de todas las coordenadas del modelo:** [ocho cartas, 612 centros y diez amenazas](starter-all-cells.md) con ramas emparejadas y horizonte prolongado. No se exporta una máscara legal de Clash.
- **Paridad del clasificador:** [puerto JVM en repeticiones independientes](starter-knight-jvm-parity.md) con los mismos falsos positivos y negativos, y coste aislado de transformación.
- **Fuentes primarias por fecha y carta:** [inventario de 485 artículos](official-history/README.md), palabras clave separadas de encabezados explícitos y de las reglas que realmente se verificaron.

- **Territorio con torre caída:** [testigo real de Gigante desplegado del lado rival y contraste con máscara simulada](starter-tower-pocket.md). No importar la grilla histórica en ese estado.

- **Ventana antes de congelarse el cuadro:** [cadencia real y lectura adicional acotada](starter-real-cadence.md), con código JVM de investigación y sin recomendar una casilla en vivo.

- **Video con el botón Detener a la vista:** [auditoría de la apertura del Caballero con Arena activa](starter-opening-active-recording.md). No confundir con el último frame de defensa de la otra grabación, tomada en pausa.

- **Qué falta para certificar una defensa:** `public-replays/StarterDefenseEvidenceGate.java` separa pausado, simulación, histórico, render de emulador y colocación aceptada en un teléfono. Sus 25 casos de prueba son sintéticos; no certifican una defensa real.

- **Separación de modos:** [prueba de entrada, sesión y tablero](starter-match-scope.md), con 15 repeticiones como negativos y un verificador que no se incluye en el APK.

- **Geometría del aro:** [la posición trasera antigua cae sobre una junta](starter-marker-grid.md); la delantera contiene una colocación observada de Mosquetera en el teléfono original, no una recomendación en directo.

- **Combos y atribución:** [carta propia, gasto y casilla en video original](starter-own-action.md) separa una Mosquetera jugada manualmente del posible apoyo sugerido por Arena.

- **Repeticiones:** [la mano rival arriba como veto de una vista jugable](starter-spectator-hud.md), comprobado con 39 muestras públicas y negativos de jugador.

- **Defensa manual observada:** [Esbirros en el puente ← y una colocación no simétrica en TV](starter-air-interception.md). No acredita una recomendación del APK.

- **¿Defensa o gasto redundante?** [18.432 pares de Esbirros con apoyo previo y presión en el otro carril](starter-air-support-sensitivity.md), comparación de simulador separada del video original.

## Cómo se usa cada resultado

1. `sync_official_index.py`, `sync_sitemap.py` y `sync_mechanics_history.py`: índice reproducible de fechas, enlaces y categorías; no copia textos ni declara cada regla leída.
2. `simulated_catalog.cpp`: matriz de consultas geométricas para ambos lados y clasificación base/evolución/héroe/campeón de esa revisión.
3. `robust_tactics.cpp`: compara cartas, casillas y demoras con no jugar. Elige solo si ninguna de las variantes empeora el daño, con desempate por coste.
4. La app solo debería recomendar en vivo si la mano, el elixir, la amenaza, el modo y una casilla real son verificables. No trasladar por equivalencia coordenadas, nivel 11, modos especiales o tablas antiguas.

Fuentes primarias principales: [Evoluciones (2023)](https://supercell.com/en/games/clashroyale/blog/release-notes/card-evolution-2/), [reglas de slots](https://support.supercell.com/clash-royale/en/articles/cards-and-decks-6.html), [temporada de noviembre de 2026](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-king-vs-king/) y [temporada de diciembre de 2026](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/).
