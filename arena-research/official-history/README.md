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

## Índice de secciones, no solo títulos

`index_official_sections.py` agrega etiquetas exactas en negrita que tienen contenido asociado y cruza los bloques de una misma publicación con su encabezado de modo. Revisado al 7 de diciembre de 2026: 961 referencias en 118 fuentes de 122 familias. Se conservan 208 referencias con alcance positivo en [el índice de modos](official-mode-card-sections.tsv): 128 de Merge Tactics y 80 de C.H.A.O.S. Las 753 sin alcance nunca se convierten por defecto en un parche estándar. `family-only` indica que se reconoció el nombre, no la forma de combate ni un valor actual. La evolución de Reina Arquera y los cambios de C.H.A.O.S de Flechas, Caballero, Gigante y Mosquetera se separan aunque aparezcan en [la misma publicación oficial](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/). No es un censo completo: las menciones en prosa o con etiquetas ambiguas no se promueven automáticamente.

Cómo regenerar (el caché es el generado por los scripts anteriores, no se versiona):

```sh
python index_official_sections.py --roster ../card-coverage-audit.tsv \
  --articles official-article-index.tsv --cache /ruta/al/cache \
  --out /tmp/arena-official-card-sections.tsv --as-of 2026-12-07
ARENA_FULL_SECTION_INDEX=/tmp/arena-official-card-sections.tsv python test_official_sections.py
awk -F '\t' 'NR==1 || $3!="unscoped"' /tmp/arena-official-card-sections.tsv
```

## Fecha de publicación vs. fase anunciada

El [cuadro de fechas](official-phase-dates.tsv) conserva 35 encabezados fechados en 22 artículos, de los cuales 5 se sitúan después y 14 antes de la fecha de publicación del documento. Esto importa para no adjudicar dos cambios distintos de una carta al mismo día: [agosto de 2026](https://supercell.com/en/games/clashroyale/blog/news/final-august-balance-changes-826/) separa los días 4 y 26; [septiembre de 2026](https://supercell.com/en/games/clashroyale/blog/release-notes/september-balance-changes-2027/) incluye el 8 y el 16 aunque el índice de publicación dice 23. El script solo acepta encabezados explícitos cercanos a la publicación y no supone que una fecha anunciada confirme el despliegue real. Pasó pruebas de cambio de año, fechas imposibles y separación de fases. No suministra estadísticas al APK.
