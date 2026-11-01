# INJECTOR · Android

Aplicación Android nativa sin Termux ni APIs pagas. Contiene un laboratorio controlado con pruebas reales de **XSS**, **SQL injection** contra SQLite y **acceso indebido a documentos** con comparación de modo vulnerable/corregido. Incluye auditoría pasiva de cabeceras HTTP y TLS de sitios web indicados por el usuario (no ejecuta exploits en sitios externos).

## Instalar

En **Actions → Build INJECTOR APK** se publica `INJECTOR-Android-APK` (contiene `app-debug.apk`). Para descargar se necesita iniciar sesión en GitHub si el repo es privado. Descomprimir el artefacto e instalar el APK en Android. No hace falta Termux ni root.

## Compilar

`gradle :app:assembleDebug` con JDK 17 y Android SDK 35. GitHub Actions lo compila automáticamente al subir al branch `injector-android`.

## Uso

1. Abrí INJECTOR y elegí **vulnerable**; ejecutá los tres casos de laboratorio.
2. Elegí **corregido** y repetí: la misma entrada ya no supera la defensa.
3. Podés introducir la URL de una página propia y ejecutar auditoría **pasiva** de cabeceras. La aplicación no ataca ni intenta explotar la web indicada.
4. Exportá el informe JSON para presentar evidencia.

## Límites

Los casos de inyección son reales pero operan sobre el entorno de prueba integrado; no puede identificar cualquier vulnerabilidad en cualquier web. La auditoría externa analiza señales de configuración y no certifica que una página sea segura o vulnerable. Los resultados XSS positivos corresponden a ejecución dentro de un iframe de demostración aislado.
