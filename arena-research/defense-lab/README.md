# Arena inicial: ensayo sintético y separado de una defensa

Este módulo **no forma parte de Arena**, no actualiza nada y no solicita permisos. Instala un paquete distinto en un emulador de CI, pinta un tablero ficticio que él mismo controla e imprime qué decidió el validador. No captura ni realiza toques.

Se ensaya, con datos deliberadamente sintéticos, la unión de las piezas que necesitaría una futura defensa de Mini P.E.K.K.A. frente a un Caballero rival: instante, captura preparada y visible, huellas de tablero y HUD que coinciden, dos observaciones en movimiento, carta propia con precio y elixir, y casilla aceptada por el banco de ensayos. El texto separa **tu carta**, **la amenaza rival** y **la ubicación**. El marcador vence aunque ningún fotograma nuevo lo sustituya. Un replay no se convierte en una captura activa por cambiar una bandera del HUD.

El caso positivo sirve para probar el dibujo y las condiciones, no la posición real en el Redmi. La prueba de presentación de CI toma imágenes del propio emulador y comprueba el centro de la marca, borrado y controles negativos. No se distribuye un APK y no incluye grabaciones, modelos privados ni activos de Clash Royale. Tampoco es todavía un lector de pantalla: se mantiene fuera del producto mientras no pueda demostrarse la misma cadena en la partida real.

## Contraste con tres grabaciones originales (sigue siendo fuera de la app)

Un lector mide tablero por separado del de mano y elixir. El ensayo los une sólo si coinciden el instante, la huella de imagen y la huella del tablero registrado. Se leyeron 191 cuadros; **172** se registraron y coincidieron en ambos caminos. Ninguna grabación puede pedir que se dibuje un aro: aun con carta, rival y casilla, el origen archivado no se transforma en captura activa.

- A: 31 cuadros del Caballero izquierdo sin reloj, ninguno con Mini P.E.K.K.A. propio y asequible en esa misma lectura. La mano se estaba arrastrando o el HUD estaba tapado/insuficiente.
- B: 14 cuadros con amenaza y Mini propio asequible. El botón decía Iniciar. Simular sólo la bandera de captura produce **una** lectura que llega a evaluar el suelo (22,923 s) y se abstiene. La hierba en (101,391) coincide con 76 referencias tranquilas (diferencia media 0,76 canales de RGB; ningún píxel del recorte superó 45), pero eso **no** prueba que el juego acepte allí una tropa terrestre. Los fotogramas posteriores repetidos tampoco sirven.
- C: 76 cuadros registrados en el tramo activo tranquilo. Ninguno inventa un Caballero rival ni estima una defensa inexistente.

La regresión de reloj incluye ahora un instante corrupto del futuro: se rechaza sin bloquear una observación legítima posterior. `test/build-fusion-trace.py` recibe archivos locales ya generados por los dos lectores y el detector independiente; no contiene imágenes ni huellas de personas. `test/ArchiveFusionProbe.java` valida una transcripción del ensayo, no opera sobre el teléfono.
