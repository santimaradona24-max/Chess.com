# Prueba de sensibilidad de defensa con la mano observada

El escenario original del Redmi que aporta elixir alto mostró, en esa ventana, Esbirros, Gigante, Mini P.E.K.K.A. y Mosquetera. Eso se usó como **mano disponible**, no como prueba de que Arena acertó. Modelamos incertidumbre en posición y demora para un Caballero solo, y contrastamos la situación con Esbirros o Mosquetera enemigos y con dos defensores propios ya activos.

- **20.736** despliegues efectivamente pagados en el simulador; **2.304** intentos quedaron fuera de su máscara. Se probaron ambos carriles, dos condiciones de torre, tres posiciones en cada eje, cuatro demoras y cinco desplazamientos de casilla por candidato. Las filas 15 y 11 son comparaciones **del modelo**.
- Contra Caballero solo, la opción Esbirros sin daño al cabo de 240 ticks se observó en **534 de 576** ensayos válidos cerca del río; Mini evitó daño en **576 de 576**. No son resultados en partidas reales ni a los niveles iniciales exactos.
- No basta “vimos Caballero”: con Esbirros enemigos presentes, jugar Esbirros propios en la zona del río **empeoró 339 de 576** resultados a los 240 ticks, frente a no jugar. Con Mosquetera enemiga, esa opción no logró cero daño en ninguno. Los aliados y el segundo rival cambian la recomendación.
- El horizonte importa: Gigante parecía evitar todo daño ante Caballero solo, pero el Caballero enemigo seguía activo al final de los **576 de 576** ensayos en esa zona. Eso no certifica una defensa resuelta. No aprobar una carta solo por el marcador de torre.
- Si ya se habían colocado dos defensores, en esta configuración no hacía falta gastar para evitar daño. No inferir por esto que cualquier presencia propia alcance.

Correr starter_counter_sensitivity.cpp con el mismo simulador fijado y las opciones C++ del barrido del catálogo. El TSV mantiene las dos longitudes y separa daño, supervivencia enemiga y deterioro contra el control. Este experimento no calibra casillas ni inserta una política nueva en el APK.
