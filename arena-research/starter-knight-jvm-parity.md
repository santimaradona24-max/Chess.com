# Caballero: implementación JVM de investigación y controles independientes

El detector sigue fuera del APK y no emite ni puede accionar jugadas. El puerto
JVM lee un banco preparado localmente y recibe una secuencia de imágenes. No
incluye imágenes, bancos, credenciales, rutas privadas ni otros datos de video
en el repositorio. Usa regiones registradas, placas segmentadas de cuatro
vecinos, descriptor RGB/HSV por celdas, veto de reloj de aparición y asociación
unívoca a través del tiempo, incluyendo las otras placas aun si no parecen
Caballero. En perspectiva propia, el JVM reconstruye la transformación entre
las dos cámaras y calcula de nuevo el movimiento adyacente de cada carril; una
placa reconocida en un cuadro duplicado no suma observación independiente.

- Verificación por estadio: nueve repeticiones disjuntas, huellas SHA-256
  según la colección, 4.287 muestras / 5.715 placas / 146 apariencias / 61
  pares / 49 pares después del veto. Contra los resultados anteriores no
  añadió ni quitó ningún par. En 315 muestras con comparación explícita, 489
  placas coincidieron y la mayor diferencia de puntuación fue 0,00003011.
- Entre esos 49 pares se conserva el falso positivo Ariete de Batalla en
  Arena 3, documentado antes. Dos partidas de Arena 1 no arrojaron pares.
  Nunca es autorización para un ajuste universal en modos diferentes.
- En una captura local privada ya anotada se compararon las 78 muestras
  registradas y elegibles (54 cortes), incluidas 36 placas; no cambió el
  resultado de ninguna. En 74 comparaciones adyacentes, dos pares
  preseleccionados sí tenían movimiento local (742/485 píxeles
  respectivamente). Dos candidatos siguientes tenían cero y siguen siendo
  duplicados. Es evidencia de identidad y avance, no una validación física
  de casilla, una recomendación nueva o una auditoría del APK instalado.
- 46 pruebas sintéticas cubren tamaños, testigos de reloj, bordes temporales
  y espaciales explícitos, ambigüedad incluso con un candidato negativo,
  épocas, falta de fotograma nuevo y conteo por carril. Sólo se comparan
  bytes RGB exactos para el movimiento de proximidad, nunca se interpreta
  el elixir en este JVM.

El banco y los umbrales no se ajustaron contra esas nueve partidas. La ruta
Python sigue disponible como oráculo independiente; la diferencia pequeña de
puntuación se debe a detalles del redondeo bicúbico, no a un umbral cambiado.
La normalización JVM se confrontó con la versión PIL, no contra MediaProjection
en un Redmi en tiempo real. No extender ni distribuir hasta confirmar modo,
mano, coste, amenaza, casilla legal y aro de forma independiente.

## Repetición

Desde `public-replays`, compilar en un directorio temporal (sólo JVM, no APK):

```sh
javac -d /tmp/arena-jvm StarterKnightEvidence.java StarterPlayerProjection.java StarterKnightEvidenceTest.java
java -cp /tmp/arena-jvm StarterKnightEvidenceTest
OPENBLAS_NUM_THREADS=1 python check_starter_knight_jvm.py \
  --source . --public <seis-videos-banco> --query <nueve-videos-control> \
  --meta blind-tv-qualified.json --old-results <salidas-previas-python> \
  --classes /tmp/arena-jvm
```

`--player` es opcional y sólo lee el par local ya registrado
`replay-exact.csv` y `replay-exact.rgb`; no exportarlos. Mantener sin cambios
las reglas de lanzamiento: la prueba sigue sin confirmar un lanzamiento
legal y visible en una partida del usuario.

## Regresión de las tres capturas y costo de transformación

Al ampliar el reprocesado local de una a tres grabaciones, pasaron 291
cuadros elegibles de 504 (66 + 78 + 147); los otros 213 cortan el
seguimiento. En 275 pares adyacentes coincidió el conteo de movimiento
de ambos carriles, incluidas las dos muestras nuevas del mismo Caballero.
Una grabación no tenía placas candidatas y la otra sólo tenía una, sin par:
son controles negativos, no errores del ensayo. El JVM obtiene ambas
mediciones directamente del campo normalizado, no del HUD rival de RoyaleTV.

El camino JVM ahora transforma sólo y=365–579 (toda región que podría leer
la placa, el descriptor o el reloj) y reutiliza el búfer. En tres procesos
alternados, seis vueltas cronometradas sobre 78 campos por proceso, el
checksum de todas las detecciones fue idéntico a proyectar la imagen
completa. Medianas de proyección: 2,93–3,44 ms → 1,66–1,70 ms;
p95 del bloque entero: 5,48–6,04 ms → 3,94–4,51 ms. Es un microbenchmark
JVM de escritorio; no captura, latencia de la app ni consumo en el Redmi.
`StarterKnightLocalBench.java` permite repetir con el banco binario local
(2 enteros de conteo de 32 bits y sus vectores 360×float64 big-endian) y un
archivo local de campos (cantidad int32 big-endian seguida de RGB
384×345). No subir esos archivos a GitHub.
