package ec.edu.puce.obrastock.domain.repository

import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.MiembroObra
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.ResultadoSincronizacion
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.Usuario
import kotlinx.coroutines.flow.Flow

/*
 * Contratos de repositorio (inversión de dependencias).
 * El dominio define QUÉ necesita; la capa de datos decide CÓMO (Room, Retrofit, DataStore).
 * Las operaciones de red devuelven Result para que la UI muestre éxito o error.
 */

interface AuthRepository {
    /** Usuario con sesión iniciada, o null. Sobrevive al cierre de la app (DataStore). */
    val usuario: Flow<Usuario?>

    suspend fun iniciarSesion(email: String, password: String): Result<Usuario>

    /** Devuelve el usuario si la cuenta quedó activa, o null si debe confirmar su correo. */
    suspend fun crearCuenta(nombre: String, email: String, password: String): Result<Usuario?>

    /** Vuelve a leer el perfil (por si el administrador cambió el rol). */
    suspend fun refrescarPerfil(): Result<Usuario>

    suspend fun cerrarSesion()
}

interface PreferenciasRepository {
    /** true = Color Dinámico (Material You); false = paleta del diseño de ObraStock. */
    val colorDinamico: Flow<Boolean>
    suspend fun cambiarColorDinamico(activo: Boolean)
}

interface ObraRepository {
    fun observarObras(): Flow<List<Obra>>
    fun observarObraActiva(): Flow<Obra?>
    suspend fun seleccionarObra(obraId: Long)
}

interface InventarioRepository {
    fun observarBodega(obraId: Long): Flow<List<MaterialEnBodega>>
    fun observarMaterialEnBodega(obraId: Long, materialId: Long): Flow<MaterialEnBodega?>
    fun observarMovimientosDeObra(obraId: Long): Flow<List<Movimiento>>
    fun observarMovimientosDeMaterial(obraId: Long, materialId: Long): Flow<List<Movimiento>>
    fun contarPendientes(): Flow<Int>

    /** Guarda en Room (funciona sin internet). Devuelve el id local. */
    suspend fun registrarMovimiento(movimiento: Movimiento): Long
}

interface SincronizacionRepository {
    /** POST de lo pendiente y GET de obras, catálogo, existencias y movimientos hacia Room. */
    suspend fun sincronizar(): Result<ResultadoSincronizacion>

    /** GET: precio de referencia actual de un material. */
    suspend fun obtenerPrecioReferencia(materialId: Long): Result<PrecioReferencia>

    /** DELETE en el servidor y luego en Room. */
    suspend fun eliminarMovimiento(movimiento: Movimiento): Result<Unit>

    /** Programa una sincronización en segundo plano para cuando haya conexión. */
    fun programarSincronizacion()
}

/** Operaciones del administrador: siempre en línea contra el servidor. */
interface AdminRepository {
    suspend fun listarUsuarios(): Result<List<Usuario>>
    suspend fun cambiarRol(usuarioId: String, rol: Rol): Result<Unit>

    suspend fun listarObras(): Result<List<Obra>>
    suspend fun crearObra(nombre: String, ubicacion: String): Result<Obra>
    suspend fun actualizarObra(obra: Obra): Result<Unit>
    suspend fun eliminarObra(obraId: Long): Result<Unit>

    suspend fun listarMiembros(obraId: Long): Result<List<MiembroObra>>
    suspend fun agregarMiembro(obraId: Long, usuarioId: String): Result<Unit>
    suspend fun quitarMiembro(obraId: Long, usuarioId: String): Result<Unit>

    suspend fun listarCatalogo(): Result<List<Material>>
    suspend fun crearMaterial(material: Material): Result<Material>
    suspend fun actualizarMaterial(material: Material): Result<Unit>

    suspend fun listarMaterialesDeObra(obraId: Long): Result<List<Pair<Material, Double>>>
    suspend fun asignarMaterial(obraId: Long, materialId: Long, minimo: Double): Result<Unit>
    suspend fun quitarMaterial(obraId: Long, materialId: Long): Result<Unit>
}
