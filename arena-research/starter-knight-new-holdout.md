# Caballero: banco fijo en nueve repeticiones nuevas

Probé el mismo detector y los mismos umbrales sin retocar sus parámetros
tras conocer los resultados. El entrenamiento usa las seis repeticiones
documentadas en la auditoría anterior. Esta segunda lista es **disjunta**:
seis partidas de Arena 1 y tres controles de Arena 3. Verifiqué los bytes
contra las huellas SHA-256 del publicador. El detector no leyó el mazo
rival de los archivos de metadatos; sólo leyó video, velocidad, comienzo y
fin declarados. La revisión visual fue después de ejecutar el detector.

| Colección | Muestras temporales | Placas | Apariencias | Pares con veto de reloj |
|---|---:|---:|---:|---:|
| Seis casos nuevos de Arena 1 | 2.733 | 3.395 | 131 | 48 |
| Tres controles nuevos de Arena 3 | 1.554 | 2.320 | 15 | 1 |

En Arena 1, 46 de 48 muestras admitidas mostraron al Caballero directamente.
Las otras dos estaban bajo un efecto de corona; los cuadros anteriores
permitieron seguir al Caballero del mismo grupo. La torre propia de ese
carril ya había caído. Acertar el actor no autoriza colocar una defensa
como si la torre siguiera en pie. Dos de seis partidas no dieron pares
admitidos en la ventana: no es una medición de sensibilidad del juego.

Fuera de Arena 1 hubo un **falso Caballero**. Al ampliar el recorte y mirar
los cuadros siguientes, era un Ariete de Batalla. La placa de nivel es una
ayuda de trayectoria, no identidad; incluso el veto de reloj se equivoca.
No se ha integrado el detector en la distribución ni se puede activar con
sólo ver un color o un borde de placa.

## Estado de la torre: coincidencia afirmativa, no de ausencia

También contrasté los dos techos de las Princesas con bancos de Starter
existentes y una comparación por secciones alineadas. El objetivo es admitir
una torre claramente en pie, no declarar destrucción cuando no se ve:

- En 438 muestras propias registradas de las tres capturas, ambos techos
  coinciden. En la escena del Caballero con 10 de elixir, a 22.833 s la
  correlación de techo completo es 0,980 a la izquierda y 0,999 a la derecha.
  Esas 438 muestras no contienen una caída completa de torre.
- En 16 muestras tranquilas del control público, coinciden ambos techos. En
  el caso de Mini P.E.K.K.A. histórico con la torre izquierda ya bajo presión,
  el método por secciones pudo confirmar ambas torres en 6 de 20 muestras
  (el parche completo sólo en 1 de 20). Si un Gigante o un efecto tapa el
  techo se conserva «no confirmado».
- En dos ventanas de caída de la torre derecha (10 y 24 cuadros), ningún
  techo derecho fue declarado en pie. En otros cuadros de combate ambos
  pueden ser desconocidos. No se extrapola a otras arenas, skins, modos
  ni posiciones de torres. No es certificación de casilla.

Método fuera del APK: `public-replays/temporal_knight_audit.py --public
<repeticiones-entrenamiento> --query-public <repeticiones-nuevas> --metadata
public-replays/blind-tv-qualified.json --out <salidas-locales>`. El archivo
`starter_tower_presence.py` usa los mismos marcos y sólo registra puntuaciones
por torre. No tomar estos resultados como verificación física del aro.
