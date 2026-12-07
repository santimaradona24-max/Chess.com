# Movimiento simultáneo cerca del puente

Parche privado: cuando hay varias placas rivales, cada una mantiene su propia trayectoria. Solo se hereda movimiento con un antecesor y un sucesor inequívocos; si se mezclan o separan sin identidad clara, no se hereda. La señal sigue diciendo que hay movimiento rival, **no** identifica la carta ni dibuja una jugada.

Sobre seis repeticiones públicas se compararon las ventanas entre el cambio a reproducción ×4 y el final anotado: **3.428 cuadros** a 12 fps de video, equivalentes a 3 fps de juego. Se registraron **220 cuadros con señal** en la versión anterior y **513** con el rastreador separado. Son **309 cuadros con un carril nuevo**, a veces además de otro ya detectado; ninguno perdió un carril previo. La revisión visual de 61 grupos del corpus completo encontró tropas/placas rivales en los recortes, pero no etiqueta todos los negativos ni prueba que se siguió la misma entidad en todos los cuadros. Un grupo cayó después del final y no está incluido en el cómputo anterior.

| Repetición | Cuadros del tramo ×4 | Antes | Después | Carril añadido |
|---|---:|---:|---:|---:|
| 165452 | 864 | 36 | 73 | 40 |
| 165708 | 771 | 60 | 88 | 35 |
| 170301 | 323 | 34 | 67 | 34 |
| 170725 | 476 | 34 | 86 | 53 |
| 170926 | 474 | 13 | 93 | 80 |
| 171130 | 520 | 43 | 106 | 67 |

Los tres recortes originales del Redmi, con verificación del HUD propio y bloqueo por carta seleccionada, conservaron exactamente las 8 señales de los 123 cuadros evaluados. No son una prueba de partida en tiempo real. Esta comparación usa la celda de lectura aproximada al visor, jamás un punto de toque; el visor no es una partida reconocida por el APK.

Para repetir la comparación de visor: compilar fuera del APK el probe Java y la clase BridgeContact de cada revisión, decodificar el video a RGB 384×854 a 12 fps, pasarlo al probe como entrada estándar e invocar con argumentos 12 y 4. Filtrar el CSV por los tiempos speed_change_at_s y battle_end_s de cada metadato; 1 es carril izquierdo, 2 derecho, 3 ambos. Referencias y SHA-256 en real-replay-witnesses.json.
