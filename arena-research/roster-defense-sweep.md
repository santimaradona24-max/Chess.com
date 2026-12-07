# Barrido defensivo del catálogo simulado

Modelo fijado en [ClashRoyaleAi, ec28641](https://github.com/itzik123/ClashRoyaleAi/tree/ec28641b59e08967dca6b9b8c86d10f2f391182e). **Es un contraste del modelo, no una certificación para partidas.** No contiene todas las cartas ni todos los cambios actuales, ni reproduce las casillas exactas que se abren al caer una torre. La tabla no alimenta a Arena.

- **4.225.824** jugadas pagadas y verificadas en el simulador, contra **148** actores/formas del catálogo simulado: 93 base, 38 evoluciones, 9 héroes y 8 campeones. Los **25 hechizos rivales** no se lanzaron en este experimento de actores; Flechas y Bola de Fuego sí participaron como respuestas.
- Cada actor aparece en cuatro estados: dos carriles espejados y dos combinaciones fijas de distancia y estadísticas de torre. Se compara no jugar contra las ocho cartas propias, todas las casillas legales del modelo y demoras de 0, 2 y 4 ticks. Una casilla candidata debe tolerar un paso ortogonal y esas tres demoras. Se verifica que la escena origen siga intacta.
- **14** actores no hicieron daño en ninguno de los cuatro controles. Entre los otros **134**, quedaron **133** con respuesta que cumple el criterio y uno sin respuesta robusta (**Arbusto Sospechoso base**) bajo estas configuraciones y este horizonte, no en todas las situaciones del juego.
- Una primera agregación contaba el cero daño de un control sin presión como “cero mejora porcentual”, aunque 0/0 no era informativo. La corrección recuperó 10 respuestas. Si una jugada introduce daño que no existía en su control, se rechaza de todas maneras. El cambio solo afecta la evaluación; los ensayos se repitieron.
- El primer criterio es mejora mínima positiva sin daño de más; entre cartas el coste menor desempata tras la mejora mínima. Eso favorece respuestas baratas como Caballero. Ni esa frecuencia ni las coordenadas del simulador son recomendaciones en vivo.

## Repetición

Desde esta carpeta, usar el descargador fijado y compilar solo el experimento de escritorio (no el APK):

    python fetch_pinned_simulator.py
    mkdir -p roster-logs
    g++ -std=c++17 -O3 -Isim/include -Isim/include/rendering -Isim/include/entities -Isim/include/core -Isim/include/core/stats roster_defense_sweep.cpp -o roster-logs/roster
    for i in 0 1 2 3 4 5; do roster-logs/roster "$i" 6 > "roster-logs/$i.log" & done
    wait
    python summarize_roster_sweep.py roster-logs roster-defense-summary.tsv

La fusión comprueba el pie de cada fragmento, que no haya formas repetidas o ausentes, que estén las ocho respuestas por rival con presión y que los ensayos pagados concuerden con las casillas rechazadas. La tabla conserva un ID del modelo y el resultado, no mueve coordenadas al APK.
