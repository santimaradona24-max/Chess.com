# Arena | Reconstrucción técnica, candidata de laboratorio

Base de comparación: Arena 10, commit f52ee44210c4c485c5aa881f0cac52daf15925ce. La rama de reconstrucción no cambia la versión pública ni la firma del canal.

| Hallazgo reproducible en código | Corrección | Prueba |
|---|---|---|
| Un consejo textual asignaba un lugar y al mismo tiempo anulaba la vigencia que lo habilita. | Acción, motivo y lugar se publican juntos, con una sola fecha de expiración. Las notas de movimiento no tienen casilla. | GuidanceFrameTest: expiración total, coordenadas, lado, escena y orden de captura. |
| «Defensa · Mini P.E.K.A.» elegía una carta según prioridad fija a partir de píxeles que cambiaron. No identificaba enemigo ni veía dónde se podía defender. | Nunca se propone Mini ni un hechizo a partir de movimiento sin identificar. «Amenaza sin confirmar» conserva solo la flecha del lado observado. | Las 70 manos y los 11 niveles de elixir no deben producir aros ni instrucciones de defensa ante actividad sin identificar. |
| La apertura alternativa omitía el espacio de los dos puentes. | La comparación de cada puente entra en los bloqueos de apertura de la alternativa. Una lectura de costo contradictoria o desconocida impide un aro en esa ruta. | Pruebas de puente izquierdo, derecho, ambos, costo y mano incompleta. |
| El texto no distinguía la carta propia de la amenaza. | Cada par ya verificado lleva «Jugá…», «Contra…» y el lugar de la coordenada registrada. | Reproducción Android con aro real y textos del mismo resultado antes de retirar la jugada. |
| El menú de distribución mezclaba permiso, captura, botón y modos de prueba. | Una portada con una sola acción de preparación/retirada y un acceso a Actualizaciones. El laboratorio es independiente de la interfaz distribuida. | Prueba de portada, cancelación de consentimiento, navegación y estado inicial del actualizador. |
| La interfaz de actualización no tenía jerarquía clara. | Tarjeta de versión y estado, acción de búsqueda y botón de instalación solo ante una oferta. Se conserva verificación de APK y firma. | Laboratorio HTTPS anterior más navegación por la superficie nueva. |

### Cobertura que sí existe y lo que falta

- Castillo: Mago eléctrico → Gigante Noble, con carta, costo, elixir, torre, trayectoria y casilla validados por evidencia de ese escenario. Metal: Murciélagos → Barril de esqueletos, con evidencia propia de esa arena. Estas dos defensas no se trasladan por igualdad de nombre o por el color del tablero.
- Arena inicial: las dos casillas medidas de apertura no son casillas de defensa. El comparador no distingue Mini P.E.K.K.A., Gigante normal, tropas aéreas, aliados y efectos. El modo de misterio se abstiene: no se fabrica una ubicación.
- El mazo cubierto por políticas simuladas no equivale a una mano completamente visible: el banco inicial no incluye Arqueras. Esbirros, Flechas y Bola de Fuego necesitan blanco/valor verificable, no solo movimiento genérico. Mini P.E.K.K.A. requiere amenaza terrestre observada y un punto de intercepción probado.
- La prueba de teléfono real y las aperturas/defensas no cubiertas no se dan por aprobadas. Para ampliar a otra defensa se necesitan cuadros reales contrastados: amenaza visible (falso positivo aliado, aéreo o efecto), lectura/posición de tu carta y elixir, casilla libre legal, retiro tras gastar o cambiar el tablero.

## Auditoría de las reglas de Clash Royale (7 de diciembre de 2026)

Estas fuentes describen reglas y estrategia, no certifican dónde colocar una carta en nuestros videos:

- [1v1: ciclo, intercambio de elixir y presión en el carril opuesto](https://support.supercell.com/clash-royale/en/articles/1v1-battle-2.html). Cuatro cartas para volver a una carta es una regla de contexto normal; sin historial continuo de jugadas del rival no se debe dar por descartado un counter. Presionar otro carril solo es opción si queda una defensa pagable y la amenaza observada lo permite.
- [Elixir: producción por minuto, tiempo extra y diferencias por modo](https://support.supercell.com/clash-royale/en/articles/elixir.html). Leer costo y saldo actual; no inferir automáticamente el elixir rival ni extrapolar el ritmo a 2v2, modos especiales o eventos.
- [Cartas y mazos: variantes, nivel estrella y modos](https://support.supercell.com/clash-royale/en/articles/cards-and-decks-6.html) y [Evoluciones](https://support.supercell.com/clash-royale/en/articles/card-evolution-8.html). Clasificar forma normal, estelar, evolución y héroe como casos diferentes de observación; una coincidencia visual débil o un costo igual no identifican la carta.
- [Héroes: Mini P.E.K.K.A., Mosquetera, Gigante y Caballero](https://supercell.com/en/games/clashroyale/blog/release-notes/december-update-2025/). La habilidad y la forma pueden cambiar daño, tiempo o movimiento; no aplicar reglas de la variante base automáticamente.
- [Temporada de diciembre: Draft y modificadores en C.H.A.O.S.](https://supercell.com/en/games/clashroyale/blog/release-notes/new-season-fight-the-holiday-spirit/). No tratar un evento como 1v1 estándar porque el tablero se parezca; confirmar el modo y bloquear reglas desconocidas.
- [Arquetipos y armado desde atrás](https://supercell.com/en/games/clashroyale/blog/fun/archetype-deck-challenge/). Gigante con apoyo es una construcción, no una secuencia garantizada: después del primer gasto hay que volver a observar antes de indicar el siguiente.

### Qué debe demostrar el detector para cada carta del mazo

Costos de la variante base según el mazo modelado; en vivo el costo visible decide. Un caso táctico simulado no demuestra lectura ni rendimiento real.

| Carta | Uso candidato | Evidencia mínima y contraejemplo |
|---|---|---|
| Caballero (3) | Apertura registrada, o contención terrestre | Verificar enemigo terrestre y casilla; no desvía a un atacante que solo apunta edificios. |
| Arqueras (3) | Apoyo antiaéreo o división | Falta su referencia en ese banco de mano; no completar la casilla silenciosamente ni asumir que ambas defenderán. |
| Esbirros (3) | Respuesta aérea o respuesta a tierra sin antiárea confirmado | Confirmar blanco alcanzable y amenaza de salpicadura; no elegir por prioridad fija. |
| Flechas (3) | Grupo vulnerable o cebo | Validar área de impacto, momento y valor; no apuntar a una mancha de movimiento. |
| Bola de Fuego (4) | Grupo o apoyo en área de impacto | Confirmar agrupación y valor con niveles observados; no vender un impacto a una torre sola como defensa. |
| Gigante (5) | Construcción o contraataque apoyado | No usar como respuesta genérica; confirmar reserva, carril, contraamenaza y si el apoyo todavía vive. |
| Mosquetera (4) | Soporte y defensa aérea | Confirmar rango/línea, tiempo y una casilla que no exponga la carta a daño conocido. |
| Mini P.E.K.K.A. (4) | Interceptar una amenaza terrestre | Propiedad, tipo y trayectoria verificadas. No sirve para un Globo y la casilla de apertura del Caballero no prueba una intercepción. |

### Comparación de enfoques de lectura

1. **Plantillas actuales:** baratas y verificables para una arena, carta y pose medidas. Mantenerlas como referencia y regresión, no escalarlas por extrapolación.
2. **Seguimiento temporal con evidencias separadas (preferido):** registro de tablero → detección de propiedad/variante → trayectoria y tiempo de llegada → lectura de mano, saldo y costo → filtro de casillas legales/libres → ranking de alternativas. Comparar con videos no usados para calibrar. Aquello que no se pudo observar queda como desconocido, no como negativo ni como una jugada inventada.
3. **Enumerar jugadas como un motor de ajedrez:** la mano rival, recursos, variantes y tiempos no son completamente observables. Un simulador puede comparar respuestas controladas, pero no debe declarar «mejor jugada en vivo» si esas entradas se supusieron.

Criterios de salida: medir falsos aros por minuto y error de casilla, latencia captura→dibujo (mediana y P95), cuánto dura el consejo, cuándo se retira y cuántas amenazas realmente reconoció. Separar repeticiones positivas/negativas, emulador y Redmi físico. El objetivo es menos falsas recomendaciones, no que siempre aparezca un texto.

### Auditoría Android y criterio de rendimiento

- [MediaProjection en Android 14](https://developer.android.com/about/versions/14/behavior-changes-14): conseguir consentimiento para una sesión nueva, no reutilizar un token revocado ni crear otra pantalla virtual con el mismo token. Cancelación debe dejar la interfaz desarmada. Pausar retira la superficie; reanudar dentro de la misma sesión válida no vuelve a pedir permiso. Si hay error o revocación, volver al estado de preparación y dar un motivo.
- [Ventanas flotantes y opacidad combinada](https://developer.android.com/reference/android/view/WindowManager.LayoutParams.html): que cada ventana esté debajo del límite no demuestra que dos overlays superpuestos dejen pasar el toque. Casos verificados se prueban con toque que llega al tablero. Queda pendiente barrer superposición panel/aro, tamaños de letra, recortes, densidades y restricciones del Redmi. No afirmar que es la causa del fallo del usuario sin capturar el caso.
- [Macrobenchmark y tiempos de cuadros](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics): medir primer cuadro útil, salidas vencidas, cuadros entrecortados y percentiles en teléfono, no inferir fluidez a partir de un emulador. Reducir trabajo cuando solo hay actividad: evaluar campo primero y no escanear todos los retratos para una nota sin carta.
- Actualizaciones: comprobar como caminos distintos «sin oferta», «oferta firmada», «permiso de instalación», «rechazo de firma/hash», «cancelación» y «vuelta desde Ajustes». La comprobación de firma y la arquitectura del canal no se sustituyen por lo que dice la interfaz.
