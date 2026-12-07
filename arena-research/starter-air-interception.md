# Defensa manual observada: Esbirros cerca del puente ←

Es evidencia nueva de cómo atacó y defendió el jugador original: **no la produjo Arena**. El Caballero rival de nivel 2 aparece frente al puente ←. La persona selecciona sus Esbirros de nivel 1 (tercer hueco, coste 3); el lector independiente ve 4 de elixir cerca de 58,34 s y 1 a 58,84 s. Se ven su nombre, los tres Esbirros azules y un reloj azul debajo del puente, alrededor de **(78,5; 377,5)** en el tablero normalizado a 384×806. El reloj es un testigo visual, no la coordenada exacta del toque; el centro de los cuerpos voladores está más arriba y no debe fijar el aro.

Cuatro cuadros consecutivos del reloj entre 60,00 y 60,75 s dieron el mismo centro por ajuste de su borde dorado; cuando el reloj termina, el quinto queda sin confirmar. En 19 muestras de 57,50–62,00 s, la torre de princesa de ese lado seguía mostrando **1400**. Su zona de texto cambia en promedio como máximo 1,34 valores RGB sobre 255 respecto de la primera muestra; es un contraste con un rótulo verificado visualmente, no una lectura automática perfecta de cada dígito. El Caballero propio y la Mosquetera propia también estaban presentes. El rival sigue visible cuando se interrumpe la grabación: **no** atribuí todo el resultado a los Esbirros ni di la defensa por cerrada.

## La otra orilla no se obtiene reflejando esta casilla

Una [repetición pública de Arena 1](https://huggingface.co/datasets/josefbednar/alphaclash-replays) del 30 de julio (171130), con el mismo mazo de ocho cartas en la perspectiva azul, muestra Esbirros propios debajo del puente →. El reloj de TV de cinco imágenes entre 11,75 y 12,08 s cae aproximadamente en x=284–286 e y=506–513. Al transferir la cámara al tablero del jugador, da **x≈284–285, y≈390–396**. Un reflejo automático de la casilla izquierda daría **x=305,5, y=377,5**: aproximadamente una casilla de diferencia y otra fila. Esto acredita **dos despliegues observados**, no un mapa universal ni un contragolpe simétrico. Una carta aérea aceptada no valida la misma ubicación para Mini P.E.K.K.A. ni para una estructura.

## Verificador fuera del APK

`audit_air_interception.py` vuelve a medir el reloj y la zona de vida sobre cuadros locales sin publicar imágenes. `StarterAirInterceptionGate` y sus 14.085 combinaciones sintéticas protegen el ensayo limitado: carta propia, elixir y casilla; dos observaciones del Caballero rival de forma base avanzando; apoyo propio en tierra; ni otro carril ni hechizo; resultado fresco. No califica este video como recomendación: la persona ya había arrastrado la carta mientras estaba el reloj de aparición rival. No hay comprobación de Arena activa, aro pintado y toque aceptado en el Redmi con el candidato nuevo.

## Detección independiente del rival y límite de elixir

Se reconstruyó desde seis archivos públicos verificados el banco de apariencias (10 Caballeros, 19 negativos). Sin usar ninguna imagen de la persona como referencia, se ejecutó el lector JVM sobre 62 muestras con tiempo nativo de la secuencia de Esbirros (61 registradas). A dos fases alternas hubo 20 pares del Caballero izquierdo con reloj despejado. A cuatro fases hubo 19. **En todas esas lecturas el elixir estaba sin confirmar** y los pares empiezan después de que el usuario ya gastó en Esbirros; no autorizan otra defensa. Las fases se solapan, así que no se suman como rivales independientes.

Como contraste, se procesaron 52 cuadros nativos de la otra secuencia (35 registrados, grabación B). A dos fases hubo tres pares en movimiento entre 22,758 y 22,923 s con elixir 10. A cuatro fases, dos de los tres pares aparecían con cero cambios locales, al congelarse la grabación. En ese tramo el botón original decía Iniciar: la evidencia es apta para estudiar la detección fuera de la app, no para certificar que Arena corrió o que el replay pide una carta nueva. El estado de captura, la casilla y el resultado siguen siendo condiciones separadas.

`run_local_knight_trace.py` une la tabla CSV y el RGB sólo locales de `ForegroundNativeTimeProbe` con el banco público y la misma implementación JVM. El banco no contiene cuadros de la persona y no se subió ningún cuadro de ambos clips.
