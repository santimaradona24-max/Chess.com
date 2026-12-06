# Decisión táctica para el mazo de ocho cartas

Prototipo offline para 1c1 estándar: Caballero, Arqueras, Esbirros, Flechas, Bola de Fuego, Gigante, Mosquetera y Mini P.E.K.K.A. No habilita sugerencias en la captura de Android y no estima daño, nivel, daño letal, ni metas vigentes sin evidencia.

## Criterios tácticos

- **Presión terrestre de estructura** (Montapuercos, Ariete o Gigante): Mini P.E.K.K.A. es candidato si llega por el carril correcto; no usar Caballero como señuelo de cartas que buscan edificios. Contra tanque más apoyo se debe medir qué amenaza importa más; cortar apoyo no equivale a parar todo el ataque.
- **Globo y otras amenazas aéreas**: Mosquetera, Arqueras o Esbirros según tiempo, riesgo de hechizo o salpicadura y cobertura; no gastar solo una carta terrestre.
- **Enjambre y cebo**: valorar Flechas si alcanzan el grupo y defienden el daño; conservarlas contra el Barril si hay una respuesta alternativa verificable. Bola de Fuego no se justifica automáticamente por tocar una torre.
- **Contraataque**: Gigante delante de apoyo superviviente del mismo carril si la otra línea es segura, se conserva una reserva y el counter observado no puede volver todavía según un ciclo estándar seguido sin huecos. Contar 4 cartas solo en el ciclo estándar; en variantes u observaciones incompletas no inferir disponibilidad.
- **Construir ataque**: Gigante desde atrás si hay ventana económica; Mosquetera es un apoyo potencial, no una segunda compra automática. Arqueras divididas cuando se llena la barra y se mide la casilla central puede repartir cobertura.
- **Dos carriles**: no asumir que un hechizo cubre ambos. Solo considerar el split si se probó que alcanza a las dos amenazas a tiempo.
- **Esperar** y **faltan datos** son resultados distintos. Nunca recomendar una carta fuera de mano, impagable o con casilla y amenaza de observaciones diferentes.

## Contrato previo a conectar la cámara

La política recibe mano completa, elixir disponible conservador, observación con ID único por sesión, modo, amenaza, lado y lista de casillas con legalidad, tiempo para intervenir y eficacia corroboradas. Cada jugada debe pertenecer al mismo instante que el tablero, mano y amenaza. Las reglas internas de mitades y carril solo rechazan contradicciones; no convierten una casilla aproximada en una posición verificada. El proveedor de observaciones debe invalidar todo al cambiar de sesión, cámara o estado; el ID no hace confiables los datos por sí solo. Ninguna regla valida los datos ocultos del rival ni asume que una variante mejorada se comporta como la carta base.

La suite Java de 132 casos cubre 11 familias de amenaza, las ocho cartas del mazo y controles de tiempo, evidencia, pago, reserva, orientación y ciclo. Son entradas anotadas, no 132 partidas. Todavía falta validar lectura y decisión juntas en secuencias reales de variedad suficiente, la ubicación que muestra el aro y su duración en el Redmi.

## Fuentes primarias

- [Supercell: táctica 1c1, intercambios y ciclo](https://support.supercell.com/clash-royale/es/articles/1v1-battle-2.html).
- [Supercell: arquetipos de mazo](https://supercell.com/en/games/clashroyale/blog/fun/archetype-deck-challenge/).
- [Supercell: guía de Gigante, Mosquetera y defensa inicial](https://supercell.com/en/games/clashroyale/ja/blog/fun/deck-1/).
- [Supercell: mazos clásicos y sus planes](https://supercell.com/en/games/clashroyale/blog/fun/list-of-classic-decks-in-the-challenge).
