# Arqueras: comprobación separada del lector de mano

El banco exacto de la rama candidata tiene siete clases: Caballero, Esbirros, Flechas, Bola de Fuego, Gigante, Mosquetera y Mini P.E.K.K.A. No contiene Arqueras. El motor sí conoce la clase Arqueras, pero eso no significa que reconozca la carta en pantalla.

Se ajustó el recorte de TV Royale con **las otras siete cartas** (no con las Arqueras a evaluar). Se agregó una muestra base de Arqueras de una repetición distinta y se conservaron sin cambios los datos de las siete anteriores. En los dos fallos retenidos la carta está elegida y desplazada en el slot; no se bajó el umbral para hacerlas pasar. El prototipo reconoce cuatro de seis a ≥0.91 y no admite ninguno de los 14 controles seleccionados (12 otras cartas y dos Arqueras atenuadas o no jugables). Son recortes puntuales de varias repeticiones, no seis partidas independientes.

El lector Java exacto, comparando banco anterior y prototipo en 280 fotogramas de tres videos Redmi (90 HUD propios registrados), no cambió ninguna lectura. Esa comparación no contiene un caso Redmi positivo de Arqueras validado independientemente. No prueba que la plantilla funcione en una partida del Redmi, ni para la Evolución, otra interfaz o carta inactiva. Este prototipo no se publica ni se considera integrado en Arena.

La herramienta `public-replays/fit_archer_bank.py` reproduce la comprobación con el banco original y las imágenes producidas por el evaluador público de mano. Escribe un banco local distinto y se niega a sobrescribir el original. Se corrió dos veces y los binarios resultaron idénticos. No se guardan imágenes, videos ni el nuevo banco en esta rama.
