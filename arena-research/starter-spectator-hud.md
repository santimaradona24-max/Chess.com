# Mano rival visible: negativo empírico de una vista jugable

Un tablero de Arena 1, incluso con mano propia abajo, puede ser una repetición. Ensayé una señal separada: en la parte superior se ve una barra magenta en un panel rojo y una fila de marcos de cartas. El prototipo exige **las dos** señales geométricas; una barra morada sola no alcanza.

| Corpus | Positivos del test | Muestras |
|---|---:|---:|
| Cinco repeticiones públicas ya identificadas | 24 | 25 |
| Dos partidas distintas de arenas bajas, de [AlphaClash Replays](https://huggingface.co/datasets/josefbednar/alphaclash-replays) | 13 | 14 |
| Grabaciones originales del jugador, con paneles y oclusiones de Android | 0 | 24 |
| Vistas de jugador en la prueba nativa Android | 0 | 3 |
| Otras grabaciones públicas, con efectos, fondos de color o menús | 0 | 29 |

Son **muestras correlacionadas por video**, no observaciones independientes. En la revisión visual, los dos no detectados seguían siendo repeticiones: uno a elixir cero y otro con la interfaz parcialmente desplazada por bandas negras. Por eso **no ver** la barra o la fila nunca autoriza tratar el video como una partida en curso. Tampoco sirve contra videos recortados que conservan sólo la perspectiva de jugador.

El script y sus cinco controles sintéticos viven en investigación, sin cambios en el APK. Se excluye por diseño de cualquier ruta de jugada automática. Los ejemplos de arenas bajas se trazan a las dos rutas fechadas 170301 y 170926 de la cámara TV del catálogo. No se suben recortes, nombres de jugadores ni huellas individuales de archivos de la persona.
