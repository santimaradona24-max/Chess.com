# Historial de fuentes de Clash Royale

**Corte: 7 de diciembre de 2026.** El [archivo público de Supercell](https://supercell.com/en/games/clashroyale/blog/) tiene
24 páginas y 143 rutas en inglés distintas en esta consulta. La unión de
los cuatro XML del [sitemap público de Supercell](https://supercell.com/sitemap.xml)
recuperó 485 enlaces de artículos ingleses: 191 notas de lanzamiento y
194 noticias, además de 100 entradas de otras clases. Consulté los 485
artículos y sus metadatos de publicación. En 467 pude aislar el texto
estructurado para el análisis; de los restantes conservo sólo la ficha.
181 títulos son candidatos de balance, actualización, temporada o rework;
no significa que se hayan trasladado 181 cambios a las reglas del motor.

- [Índice de artículos por fecha](official-article-index.tsv): fecha de
  publicación real, tipo, enlace y título. Cubre del 14 de diciembre de
  2016 al 1 de diciembre de 2026. Enero a noviembre de 2016 no se infiere
  del sitemap: la [procedencia de lanzamiento](launch-history-evidence.json)
  separa la primera demostración, el lanzamiento limitado el 4 de enero y
  el global del 2 de marzo. No están todos los parches de ese intervalo.
- [Encabezados por carta y forma](official-card-headings.tsv): 840
  coincidencias exactas en 110 publicaciones, de 122 de las 124 familias
  del catálogo local. Se exige nombre o alias ortográfico completo;
  aparte, se cuenta cuándo el encabezado dice explícitamente Héroe o
  Evolución. Una coincidencia ubica una fuente, no prueba un efecto, una
  estadística vigente ni permiso para jugarla en una casilla. Clone y
  Montapuercos no aparecen en un encabezado exacto, pero sí hay fuentes
  manualmente comprobadas para ambos.
- [Menciones de las ocho cartas de Starter](official-article-mentions.json):
  las frecuencias lingüísticas ayudan a llegar al texto, no distinguen por
  sí solas un cambio real, un ejemplo o una modalidad. No sustituyen las
  83 [reglas con alcance revisado](../current-rules-evidence.json).

Dos trampas para evitar: el artículo [Balance de septiembre](https://supercell.com/en/games/clashroyale/blog/release-notes/september-balance-changes-2027/)
dice 23 de septiembre de **2026**, aunque el nombre de la URL dice 2027.
El [enlace de marzo](https://supercell.com/en/games/clashroyale/blog/release-notes/march-balance-changes/)
se reutiliza en el archivo para 2024 y 2025; hoy resuelve a 2025. El índice
preserva la discrepancia y nunca aplica el contenido de 2025 al de 2024.

Una entrada fuera del cruce del simulador fue la [Valquiria heroica](https://supercell.com/en/games/clashroyale/blog/news/new-season-k-h-a-o-s/):
la sección de Héroes la presenta como desbloqueable en la temporada,
independientemente del modo temporal descrito en la misma página. Se agregó
al catálogo con esa procedencia, sin inferir coste ni posición de juego. El
hecho de que la palabra «Evolución» aparezca en un artículo que trata varios
modos no convierte sus modificadores en formas de colección.

## Reproducir

Desde este directorio, con Python 3.12:

```sh
python index_official_clash_archive.py --cache /tmp/arena-source-cache --out /tmp/arena-archive --as-of 2026-12-07 --fetch-articles
python index_official_card_headings.py --roster ../card-coverage-audit.tsv --articles /tmp/arena-archive/official-article-index.tsv --cache /tmp/arena-source-cache --out /tmp/arena-archive/official-card-headings.tsv --as-of 2026-12-07
```

La publicación es dinámica. El informe guarda las huellas de los XML
descargados y el recorte temporal, no los cuerpos de 485 artículos. No
guardes los HTML en el APK ni en el repositorio. La disponibilidad del juego
y los cambios no publicados se validan por otras fuentes y pruebas.
