# Servidor de ObraStock (Neon)

ObraStock usa **Neon**: PostgreSQL serverless con dos servicios que la app consume **por REST con Retrofit**:

- **Neon Data API** (compatible con PostgREST): expone las tablas como endpoints REST.
- **Neon Auth** (Better Auth): registro e inicio de sesión con correo y contraseña; emite el JWT que la Data API valida.

Los permisos por rol los aplica PostgreSQL con **Row Level Security** (`servidor/esquema.sql`).

## Proyecto actual

| Dato | Valor |
|---|---|
| Proyecto | `obrastock` (AWS US East 1, plan Free) |
| Auth URL | `https://ep-fragrant-star-bbierp78.neonauth.c-15.us-east-1.aws.neon.tech/neondb/auth` |
| Data API | `https://ep-fragrant-star-bbierp78.apirest.c-15.us-east-1.aws.neon.tech/neondb/rest/v1` |

En `local.properties` (no se sube a GitHub):

```properties
NEON_AUTH_URL=https://ep-fragrant-star-bbierp78.neonauth.c-15.us-east-1.aws.neon.tech/neondb/auth
NEON_DATA_API_URL=https://ep-fragrant-star-bbierp78.apirest.c-15.us-east-1.aws.neon.tech/neondb/rest/v1
```

## Montarlo desde cero (otro proyecto Neon)

1. **New project** → activar **Better Auth** (en São Paulo no está disponible; usar US East 1).
2. **Data API** → dejar marcado **Use Neon Auth** → **Enable Data API**.
3. **Settings → Better Auth**: **Allow Localhost** activo (la app envía `Origin: http://localhost`) y **Verify at Sign-up** desactivado para pruebas.
4. **SQL Editor**: pegar y ejecutar `servidor/esquema.sql`.
5. **Data API → Refresh schema cache**.
6. Crear tu cuenta en la app y volverte administrador:

   ```sql
   update public."Usuarios" set "USU_Rol" = 'ADMINISTRADOR' where "USU_Correo" = 'tu_correo@ejemplo.com';
   ```

## Cómo se autentica la app

1. `POST {AUTH}/sign-in/email` (o `/sign-up/email`) → cookie de sesión (7 días).
2. `GET {AUTH}/get-session` con la cookie → cabecera `set-auth-jwt` con un JWT de 15 minutos.
3. Cada petición a la Data API lleva `Authorization: Bearer <JWT>`; al vencer, la app pide otro con la cookie.
4. En el primer ingreso la app crea el perfil en `Usuarios`; el servidor solo permite crearlo como **Maestro de obra**.

## Endpoints que usa la app (Retrofit)

| Verbo | Endpoint | Uso |
|---|---|---|
| POST | `/sign-in/email`, `/sign-up/email`, `/sign-out` · GET `/get-session` | Sesión (Neon Auth) |
| GET / POST / PATCH | `/Usuarios` | Perfil propio y cambio de rol (admin) |
| GET / POST / PATCH / DELETE | `/Obras` | Obras |
| GET / POST / DELETE | `/Asignaciones` | Equipo de cada obra |
| GET / POST / **PUT** | `/Materiales` | Catálogo y precios |
| GET / POST (upsert) / DELETE | `/Existencias` | Bodega de cada obra |
| GET / POST / **DELETE** | `/Movimientos` | Compras y consumos (sincronización) |

## Cuentas de prueba

El grupo tiene una cuenta por rol (Administrador, Bodeguero y Maestro de obra) para la demostración.
Sus contraseñas se comparten por privado: el repositorio es público.

## Datos de ejemplo (opcional)

`servidor/datos_ejemplo.sql` carga datos realistas para demostrar la app:

- 18 materiales con precios de referencia de Quito.
- Dos obras más: Edificio Mirador Cumbayá, asignada al bodeguero, y Casa Familia Andrade, que solo ve el administrador.
- Unos 220 movimientos entre septiembre y noviembre de 2026. Las compras tienen proveedor y número de factura.

Necesita que las tres cuentas de prueba ya existan. Pégalo en el SQL Editor de Neon y ejecútalo. Se puede correr varias veces sin duplicar datos.
