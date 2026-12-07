# Qué sí se vio con Arena activa en los videos viejos

La secuencia usada para medir lo del Caballero rival y la lectura extra
mostraba **Iniciar**, no Detener. Era un caso de entrada para el motor,
no una falla de Arena activa capturada en vivo. No permite atribuir la
falla del usuario al ritmo de lectura. El tramo del elixir tapado por
Android tampoco prueba que la superposición estuviera activa.

Encontré otro registro en el que **sí** se distingue el estado:
172 muestras privadas a 12 Hz, con 149 cuadros cuyo botón dice
**Detener**, 22 que dicen **Iniciar** y uno ambiguo. El usuario tiene
Mini P.E.K.K.A., Caballero, Esbirros y Bola de Fuego; el campo está
quieto durante buena parte del tramo, se ve el elixir llenar hasta 10
y no se ve un aro en el video del build antiguo. En esa secuencia
Arena se pone en pausa y se vuelve a iniciar. Hacia el final una
Bola de Fuego del rival rompe el campo quieto.

Reprocesé los cuadros con el banco extraído de la compilación limpia
y las clases JVM de lectura y estrategia del mismo commit. El host
reconoce **Caballero propio, slot 2**, verificó poses y terreno,
y encuentra la opción de apertura en una casilla ya medida para
ese caso. Por ejemplo, en t15,000 s lee [4,3,3,4], 10 de elixir,
sin arrastre, tablero registrado, terreno 0; en 63 de las 80
muestras de t12,900–19,500 s produjo la forma de la indicación tras
el filtro temporal. No se admitió ninguna indicación en los
cuadros con botón visiblemente en pausa. El texto y aro sobre
Android se verificaron por separado en emulador con un reproductor
de prueba, no en el teléfono con esta compilación.

Como prueba de margen, simular todas las fases enteras de 170, 178
y 195 ms con mínimo de análisis 300 ms en ese tramo después de
retomar conserva al menos un par candidato en 543/543 fases. Esto
demuestra que perder el primer par por ritmo **no explica esta
apertura larga**: aquel resultado afectaba al caso diferente de
defensa y reproducción congelada. No acredita que Android reciba
los mismos cuadros: siguen separados permiso, lectura, composición
del aro y visibilidad en HyperOS.

`StarterOpeningReplay.java` lee RGBA local 480×1093 a 12 Hz; las
referencias de botón se toman del mismo clip y se contrastaron
visualmente. `summarize_active_opening.py` agrega el reporte.
Registrar las marcas de tiempo de esta prueba y las pruebas de
render de emulador por separado. No publicar el video, recortes
del HUD, nombres, huellas de cuadro ni la salida completa del
análisis. La nueva versión no está publicada.
