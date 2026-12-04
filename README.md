# ObraStock

Inventario de materiales de obra, con cámara y sin internet.
Proyecto Final de Programación Móvil — PUCE, Facultad de Hábitat, Infraestructura y Creatividad — Grupo 2.

## Integrantes

- Daniel González
- Dilan Mena
- Samantha Nuñez
- Juan Hoyos

## Qué hace

- **Bodega**: materiales de cada obra con existencias calculadas (compras − consumos), búsqueda, filtros por categoría y alerta de **stock bajo**.
- **Registro**: compras y consumos con validación en tiempo real. La **IA en el teléfono (ML Kit)** lee la factura (proveedor, fecha, total) y el **código de barras** del material.
- **Resumen**: comprado, usado y saldo por mes y por material; **exportar CSV** e historial.
- **Usuarios y roles** con login real: Administrador, Bodeguero y Maestro de obra.
- **Offline-first**: todo se guarda primero en Room; se sincroniza con el servidor cuando hay conexión (WorkManager).

## Requisitos

- Android Studio con **JBR 21** como Gradle JDK · AGP 8.13 · Gradle 8.13.
- `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`. Dependencias en `gradle/libs.versions.toml`.
- Servidor: **Neon** (PostgreSQL + Data API + Neon Auth). Ver **[servidor/GUIA_NEON.md](servidor/GUIA_NEON.md)**. La app ya trae las direcciones del proyecto del grupo; solo para usar otro proyecto se ponen `NEON_AUTH_URL` y `NEON_DATA_API_URL` en `local.properties`.

## Arquitectura (MVVM + Clean Architecture + UDF)

```
app/src/main/java/ec/edu/puce/obrastock/
├── domain/                 ← Kotlin puro: sin Android, Room ni Retrofit
│   ├── model/              Usuario, Rol, Permisos, Obra, Material, Movimiento, DatosFactura…
│   ├── repository/         Contratos: Auth, Obra, Inventario, Sincronizacion, Admin, Preferencias
│   └── usecase/            RegistrarMovimiento, ExtraerDatosFactura (IA), CalcularResumen, GenerarCsv
├── data/
│   ├── local/              Room (entidades, DAO con Flow, Singleton) + DataStore de sesión
│   ├── remote/             Retrofit: AuthApi (Neon Auth) y ObraStockApi (Neon Data API: GET/POST/PUT/PATCH/DELETE), DTOs, JWT
│   ├── ia/                 Analizadores ML Kit: texto (facturas) y códigos de barras
│   ├── sync/               WorkManager: sincronización en segundo plano
│   ├── mapper/             Entidad ↔ dominio ↔ DTO
│   └── repository/         Implementaciones (Dispatchers.IO)
├── di/AppContainer.kt      Inyección de dependencias manual
└── ui/                     Compose: auth, bodega, registro (cámara), resumen, historial,
                            detalle, ajustes, admin · theme · navigation (rutas @Serializable)
```

Flujo: `Compose (Stateless) ← StateFlow ← ViewModel ← UseCase ← Repositorio ← Room ⇄ Retrofit`.

## Roles

| Rol | Puede |
|---|---|
| Administrador | Crear obras, catálogo, asignar equipo y bodega, cambiar roles, registrar y eliminar movimientos |
| Bodeguero | Registrar compras y consumos en sus obras, ver el resumen |
| Maestro de obra | Registrar consumos y ver la bodega de sus obras |

Los permisos se aplican en la app **y en el servidor** (Row Level Security en `servidor/esquema.sql`).

## Base de datos (servidor y Room)

Convención: cada tabla tiene un seudónimo de 3 letras que prefija sus atributos; las llaves
foráneas conservan el nombre del atributo que referencian.

| Tabla | Seudónimo | Atributos | Servidor | Room |
|---|---|---|---|---|
| Usuarios | USU | USU_Codigo (uuid, PK), USU_Nombre, USU_Correo, USU_Rol, USU_FechaCreacion | ✔ | — (sesión en DataStore) |
| Obras | OBR | OBR_Codigo (PK), OBR_Nombre, OBR_Ubicacion, USU_Codigo (creador), OBR_FechaCreacion | ✔ | ✔ + OBR_IdLocal |
| Asignaciones | ASI | OBR_Codigo + USU_Codigo (PK), ASI_FechaAsignacion | ✔ | — |
| Materiales | MAT | MAT_Codigo (PK), MAT_Nombre, MAT_Categoria, MAT_Unidad, MAT_PrecioRefCentavos, MAT_CodigoBarras, MAT_FechaActualizacion | ✔ | ✔ + MAT_IdLocal |
| Existencias | EXI | EXI_Codigo (PK), OBR_Codigo, MAT_Codigo, EXI_Minimo | ✔ | ✔ (EXI_IdLocal) |
| Movimientos | MOV | MOV_Codigo (uuid), OBR_Codigo, MAT_Codigo, MOV_Tipo, MOV_Cantidad, MOV_CostoTotalCentavos, MOV_Proveedor, MOV_Fecha, MOV_TextoFactura, USU_Codigo (registró), MOV_FechaCreacion | ✔ | ✔ + MOV_IdLocal, MOV_Sincronizado |

En Room cada tabla tiene su llave primaria local autogenerada (`*_IdLocal`) y el código del
servidor (`*_Codigo`) con índice único. Las existencias no se guardan: se calculan como
Σ compras − Σ consumos (`EXI_Existencias` en la consulta del DAO).

## IA en el dispositivo (ML Kit)

Modelos incluidos en el APK (funcionan sin internet). CameraX entrega un fotograma a la vez
(`STRATEGY_KEEP_ONLY_LATEST`); el texto reconocido se interpreta en `Dispatchers.Default`
con reglas para facturas del SRI (`ExtraerDatosFacturaUseCase`, con pruebas unitarias).
La persona siempre confirma o corrige antes de guardar.

## Pruebas

**Unitarias (JVM, sin emulador)** — `./gradlew testDebugUnitTest` (27 pruebas)

| Clase | Qué comprueba |
|---|---|
| `RegistroViewModelTest` | El formulario sobrevive a la muerte del proceso (`SavedStateHandle`), validación en tiempo real, guardado offline + sincronización programada, datos leídos por la IA, código de barras y permisos por rol |
| `ObraStockApiTest` | Contrato REST con MockWebServer: GET, POST, PUT y DELETE, filtros de PostgREST, JSON con seudónimos de tabla y traducción de errores (401, 403, sin conexión) |
| `RegistrarMovimientoUseCaseTest` | Reglas de negocio del registro (`toDoubleOrNull`, existencias, rol) |
| `ExtraerDatosFacturaUseCaseTest` | Lectura de proveedor, fecha y total de facturas del SRI |

**Instrumentadas (en el emulador)** — `./gradlew connectedDebugAndroidTest` (6 pruebas)

| Clase | Qué comprueba |
|---|---|
| `DaosTest` | Room real: llaves autogeneradas, `Flow` reactivo, existencias = compras − consumos, sincronización offline-first |
| `IaEnDispositivoTest` | Modelos reales de ML Kit sin internet: OCR de una factura (`assets/factura_prueba.png`) y lectura del EAN-13 `7861234500017` |
