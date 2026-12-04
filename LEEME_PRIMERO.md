# ObraStock — cómo abrir y ejecutar

## Requisitos
- Android Studio (Narwhal o más reciente) con el SDK de Android 36 instalado.
- Un emulador o un celular Android 8.0 (API 26) o superior. La cámara se usa para leer facturas y códigos de barras.
- Internet (el servidor está en Neon).

## Abrir
1. Descomprimir el zip.
2. Android Studio → **File → Open** → elegir la carpeta `ObraStock`.
3. Esperar a que termine **Gradle Sync** (la primera vez descarga dependencias, unos minutos).
4. Elegir el dispositivo y pulsar **Run ▶**.

No hace falta configurar nada: la app ya trae la dirección del servidor.

## Entrar
- **Crear cuenta** desde la pantalla de inicio (contraseña de al menos 8 caracteres). Toda cuenta nueva entra como **Maestro de obra**.
- Para cambiar el rol, el administrador lo hace en **Ajustes → Administración → Equipo**.
- El primer administrador se asigna desde el editor SQL de Neon (ver `servidor/GUIA_NEON.md`).
- Las cuentas de prueba de cada rol las comparte el grupo por privado (no se publican en el repositorio).

## Instalar sin Android Studio
El archivo `ObraStock-debug.apk` (fuera de la carpeta del proyecto, en el zip) se puede copiar al celular e instalar directamente (permitir "orígenes desconocidos").

## Git (cada integrante hace sus commits)
El zip incluye el historial de git. Antes de su primer commit cada uno configura su nombre:
```
git config user.name "Nombre Apellido"
git config user.email "correo@ejemplo.com"
```
