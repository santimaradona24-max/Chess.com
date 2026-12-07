# Carta propia, gasto y casilla: qué podemos demostrar en las grabaciones

Este control está separado del APK. Los tiempos de esta página son posiciones en la grabación, no tiempos del motor mientras jugaba. Una carta que jugó el usuario no demuestra que Arena la sugirió.

## Mosquetera: colocación propia observada, no defensa certificada

Reprocesé 271 cuadros con sus marcas nativas, sin convertir a una cadencia fija. El lector de los bancos del candidato registró 270 con tablero y mano evaluables. Extraje los cinco cuadros de prueba de nuevo y el SHA-256 de cada imagen coincidió con el registrado por el lector.

| Tiempo | Estado observado |
|---|---|
| 54,566 s | Mosquetera propia en hueco 3, coste 4, elixir 7, mano sin arrastre. |
| 54,588 s | Misma carta, ahora seleccionada. |
| 55,531 s | Nombre de la Mosquetera y reloj propio de despliegue en la casilla delantera, cerca de (161, 452,5) en el tablero normalizado. |
| 55,708 s | Elixir 3, hueco vacío. El intervalo anterior con el dígito ilegible se conserva como desconocido. |
| 56,895 s | Esbirros, coste 3, reconocidos en el hueco que se liberó. |

Es una observación de colocación en el Redmi original, no una aceptación de la nueva app. Antes de seleccionarla, el Caballero propio ya estaba colocado, pero su indicación de despliegue aún estaba en pantalla. No hay dos lecturas que lo muestren **ya avanzando** en el intervalo de decisión. Por eso esta secuencia, aunque muestra una combinación humana posible, **no** habilita el prototipo conservador de apoyo. «Apoyá a tu Caballero» y «Contra un Caballero rival» son situaciones distintas.

[La guía oficial de 1v1 de Supercell](https://support.supercell.com/clash-royale/en/articles/1v1-battle-2.html) trata el apoyo como una decisión de tiempo y elixir y dice que Camino de Trofeos no iguala niveles. Estos son criterios de modo y estrategia, no una prueba de que una colocación concreta sea óptima ni de que los niveles de un torneo se puedan copiar al Redmi.

## Ocho cartas: no confundir disponibilidad con un despliegue

- **Caballero:** el original muestra una colocación propia y un gasto compatible antes de la Mosquetera; la apertura del emulador es otra prueba, no una recomendación en el Redmi.
- **Arqueras:** coste 3 observado en el mazo; el contraste visual externo no sustituye un positivo de esa carta en la mano en el Redmi.
- **Esbirros:** reaparecen en el tercer hueco, se seleccionan cuando el elixir sube y el lector ve 4 antes y 1 después. La interfaz de navegación tapa el HUD después. Sin relleno inequívoco y casilla anotada de manera comparable en este tramo, no se les acredita la secuencia completa.
- **Gigante:** mano y coste reconocidos; la indicación trasera vieja queda en laboratorio porque su centro coincide con una junta.
- **Mosquetera:** secuencia de cinco testigos de arriba, física y manual.
- **Mini P.E.K.K.A.:** candidato histórico frente a Caballero; no hay una colocación aceptada con el aro del candidato actual en el teléfono.
- **Flechas y Bola de Fuego:** no se certifica un hechizo por encontrar un reloj de tropa ni porque el rival aplicó un efecto. Faltan eventos propios de impacto con casilla/área verificadas.

## Regresiones reproducibles

- `OwnCardActionWitness` exige el mismo partido y época, cinco imágenes diferentes, carta/slot propios, coste, gasto observado, tipo de efecto, casilla con margen, y próximo hueco. Sus 1.419 casos incluyen los ocho nombres, mano y precio, duplicados, el borde viejo entre filas, recarga sin verificar y hechizos frente a relojes de tropas. Sólo la prueba de la Mosquetera se rehace aquí con los datos reales, mediante `OwnCardWitnessReplay` y `StarterNativeTimeInputs`. El reloj, el nombre y la ausencia de otro gasto son anotaciones contrastadas, no salidas de un nuevo clasificador automático.
- `StarterSupportPolicy` ensaya por separado la combinación con dos observaciones no duplicadas del **Caballero propio** que ya avanza, identifica una Mosquetera pagable y deja reserva. Rechaza despliegue en curso, rival de la misma carta, otro carril, efecto ambiguo, junta y una lectura tardía. 1.591 casos sintéticos de contraste. El único resultado afirmativo es candidato de ensayo, no un permiso para publicar ni la mejor jugada demostrada.
- No se suben grabaciones, recortes ni huellas de imágenes de la persona. Los umbrales del APK no se amplían.

Quitar el filtro de efecto del test de gasto, o quitar la verificación de tropa aliada del ensayo de apoyo, hizo fallar sus negativos independientes.
