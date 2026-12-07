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
