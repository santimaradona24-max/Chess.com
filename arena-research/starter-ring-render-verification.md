# Verificación del tamaño real del aro de Starter en emulador

La forma vieja se pasaba de una casilla: en la captura compuesta a 720×1640
su envolvente verde medía 46×44 píxeles para una casilla de unas 38×31.
El cambio de bordes no modifica el centro, la selección de carta ni las
casillas que Arena considera. Limita el trazo a la escala efectiva de cada
captura y deja sin dibujar la parte interior que lee el terreno.

GitHub Actions compiló y ejecutó el candidato exacto `86cb930`. La matriz de
Android 12/14 pasó. Se verificaron posiciones con 15 pares de pantallas y
ventanas de captura, y el render de Android midió **39×31** a 720×1640 y
**27×21** a 480×1093. En el caso alto se observó al menos 2,3 segundos de
marca continua y desaparición tras la salida del estado permitido. También
se mantienen las pruebas de toque, actualización nativa, posición de la
casilla medida y la negativa de selección de carta.

Esto verifica el **aro de apertura** sobre una repetición reproducida en
el emulador. En esta versión todavía no se demostró en el teléfono del
usuario un aro en una casilla de defensa. No se publicó el APK ni se cambió
el canal existente. Se preservó el archivo privado de evidencias de Actions.

## Lectura de elixir: medición y límites

La optimización previa coincidió con la lectura antigua 3.042 veces en
el host, pero no debe prometerse una mejora equivalente en el juego. En
transiciones registradas de dos ejecuciones separadas de Android 14, los
escenarios de video se movieron de una mediana de 14 a 13 ms del bloque
worker, y de 27 a 33 ms de edad total. Los trabajos tuvieron colas y picos
distintos; la comparación no es emparejada y las transiciones no representan
todos los fotogramas. La lectura de glifos aceleró en host; la latencia real
completa y el consumo del Redmi siguen sin medirse.
