# Arena en GitHub Actions

El repositorio de Arena debe ser privado. No copiar credenciales, grabaciones,
archivos del emulador ni el historial de pruebas. Los dos fotogramas mínimos
de `ci/fixtures/frames` tienen los nombres de jugadores cubiertos. Sus hashes y
los de los bancos visuales se comprueban antes de compilar.

- `Arena Android QA` compila sin credenciales e intenta completar la captura
  real en Android y el flujo v1 → v2 por HTTPS dentro del emulador. Sólo sube
  evidencia; ningún APK de esa tarea es distribuible.
- `Arena beta firmada` genera en Actions un candidato privado; no publica
  el APK ni modifica el canal. Sólo se habilita un candidato para la entrega
  si las pruebas del aro y la actualización pasaron y la URL y firma de
  producción se verificaron. No usar la clave de laboratorio en el producto.

El entorno privado `arena-beta` requiere los secretos de firma y las variables
fijas del flujo de publicación declaradas en el workflow. No habilitar la
publicación automática. Subir primero el APK por versión, validar su firma y
hash contra el candidato, y actualizar el manifiesto al final.
