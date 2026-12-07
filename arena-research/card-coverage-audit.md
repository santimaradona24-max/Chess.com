# Cruce del catálogo con fuentes oficiales, 7 de diciembre de 2026

El cruce reproducible distingue la identidad de la carta, su forma y el modo. No certifica el equilibrio actual ni convierte posiciones del simulador en casillas reales.

- 188 pares carta–forma: 61 coinciden en ambos conjuntos, 15 tienen fuente oficial pero faltan en la revisión del simulador, 112 solo aparecen en el conjunto del simulador utilizado por **este cruce**, no necesariamente en ninguna fuente oficial.
- Los 15 faltantes se ven en `card-coverage-audit.tsv`. Ejemplos con consecuencias directas: **Valquiria heroica**, **Gigante Evo**, **Espejo Evo**, **Reina Arquera Evo**, **Rey Bárbaro** y **Gigante Esbirro**. No se les asigna un coste, sitio de despliegue ni comportamiento a partir de otra carta.
- No alcanza con conocer el coste de una carta: un botón de habilidad puede aparecer en posiciones configurables en pantalla, y la forma no siempre se deduce por los slots rivales. Espejo Evo puede generar una evolución no desbloqueada ni equipada.
- Otro modo cambia las reglas: en Princess Gambit las evoluciones pueden estar activas sin ciclo, el plano tiene dos torres y hay muerte súbita; en C.H.A.O.S. los modificadores no son evoluciones permanentes de las cartas.
- La tabla conserva los números del simulador solo como datos de esa revisión. El archivo de evidencias guarda 77 reglas con fuente, modo, forma, fecha y condiciones, sin actualizar implícitamente otros parches o niveles.

Verificar la tabla y las fuentes: `python arena-research/reconcile_card_coverage.py`. `--regenerate` reconstruye el cruce si se aportan los dos datos intermedios recolectados (`official-known-forms.json` y `upstream-simulator-catalog.tsv`); no están en esta rama. La verificación de la tabla versionada funciona sin ellos.

Fuentes principales: [slots y mazos de Supercell](https://support.supercell.com/clash-royale/en/articles/cards-and-decks-6.html), [héroes y coste de habilidad](https://support.supercell.com/clash-royale/en/articles/heroes-4.html), [Evoluciones de noviembre](https://support.supercell.com/clash-royale/en/articles/whats-new-november-2026.html), [temporada de diciembre](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/) y [reglas publicadas de Princess Gambit](https://supercell.com/en/games/clashroyale/blog/release-notes/june-update-2026/).
