package ec.edu.puce.obrastock.data.remote

import ec.edu.puce.obrastock.data.remote.dto.CambioRolDto
import ec.edu.puce.obrastock.data.remote.dto.CredencialesDto
import ec.edu.puce.obrastock.data.remote.dto.CrearCuentaDto
import ec.edu.puce.obrastock.data.remote.dto.ExistenciaDto
import ec.edu.puce.obrastock.data.remote.dto.MaterialDto
import ec.edu.puce.obrastock.data.remote.dto.MiembroDto
import ec.edu.puce.obrastock.data.remote.dto.MovimientoDto
import ec.edu.puce.obrastock.data.remote.dto.NuevaExistenciaDto
import ec.edu.puce.obrastock.data.remote.dto.NuevaObraDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoMaterialDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoMiembroDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoPerfilDto
import ec.edu.puce.obrastock.data.remote.dto.ObraDto
import ec.edu.puce.obrastock.data.remote.dto.PerfilDto
import ec.edu.puce.obrastock.data.remote.dto.SesionDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

/**
 * Autenticación con Neon Auth (Better Auth). Base: NEON_AUTH_URL (…/neondb/auth/)
 * La sesión es una cookie; el JWT para la Data API sale de la cabecera "set-auth-jwt".
 */
interface AuthApi {
    @POST("sign-in/email")
    suspend fun iniciarSesion(@Body credenciales: CredencialesDto): Response<SesionDto>

    @POST("sign-up/email")
    suspend fun crearCuenta(@Body datos: CrearCuentaDto): Response<SesionDto>

    @GET("get-session")
    suspend fun obtenerSesion(@Header("Cookie") cookie: String): Response<ResponseBody>

    @POST("sign-out")
    suspend fun cerrarSesion(@Header("Cookie") cookie: String): Response<ResponseBody>
}

/**
 * API REST de ObraStock: Neon Data API (PostgREST sobre PostgreSQL). Base: NEON_DATA_API_URL (…/rest/v1/)
 * Los filtros siguen la sintaxis de PostgREST: MAT_Codigo=eq.5, OBR_Codigo=in.(1,2).
 * Los permisos por rol los aplica el servidor con Row Level Security.
 */
interface ObraStockApi {

    // ---------- Usuarios y roles ----------

    @GET("Usuarios?select=USU_Codigo,USU_Nombre,USU_Correo,USU_Rol")
    suspend fun obtenerPerfil(@Query("USU_Codigo") id: String): List<PerfilDto>

    /** Cada cuenta crea su propio perfil al primer ingreso (el servidor lo fuerza a Maestro de obra). */
    @Headers("Prefer: return=minimal")
    @POST("Usuarios")
    suspend fun crearPerfil(@Body perfil: NuevoPerfilDto): Response<Unit>

    @GET("Usuarios?select=USU_Codigo,USU_Nombre,USU_Correo,USU_Rol&order=USU_Nombre")
    suspend fun listarPerfiles(): List<PerfilDto>

    @Headers("Prefer: return=representation")
    @PATCH("Usuarios")
    suspend fun cambiarRol(@Query("USU_Codigo") id: String, @Body cambio: CambioRolDto): List<PerfilDto>

    // ---------- Obras ----------

    @GET("Obras?select=OBR_Codigo,OBR_Nombre,OBR_Ubicacion&order=OBR_Nombre")
    suspend fun listarObras(): List<ObraDto>

    @Headers("Prefer: return=representation")
    @POST("Obras")
    suspend fun crearObra(@Body obra: NuevaObraDto): List<ObraDto>

    @Headers("Prefer: return=representation")
    @PATCH("Obras")
    suspend fun actualizarObra(@Query("OBR_Codigo") id: String, @Body obra: NuevaObraDto): List<ObraDto>

    @Headers("Prefer: return=representation")
    @DELETE("Obras")
    suspend fun eliminarObra(@Query("OBR_Codigo") id: String): List<ObraDto>

    // ---------- Asignaciones (equipo de cada obra) ----------

    @GET("Asignaciones?select=OBR_Codigo,USU_Codigo,Usuarios(USU_Codigo,USU_Nombre,USU_Correo,USU_Rol)")
    suspend fun listarMiembros(@Query("OBR_Codigo") obraId: String): List<MiembroDto>

    @POST("Asignaciones")
    suspend fun agregarMiembro(@Body miembro: NuevoMiembroDto): Response<Unit>

    @Headers("Prefer: return=representation")
    @DELETE("Asignaciones")
    suspend fun quitarMiembro(
        @Query("OBR_Codigo") obraId: String,
        @Query("USU_Codigo") usuarioId: String
    ): List<MiembroDto>

    // ---------- Catálogo de materiales ----------

    @GET("Materiales?select=*&order=MAT_Nombre")
    suspend fun listarMateriales(): List<MaterialDto>

    @GET("Materiales?select=*")
    suspend fun obtenerMaterial(@Query("MAT_Codigo") id: String): List<MaterialDto>

    @Headers("Prefer: return=representation")
    @POST("Materiales")
    suspend fun crearMaterial(@Body material: NuevoMaterialDto): List<MaterialDto>

    /** PUT reemplaza la fila completa (PostgREST exige todas las columnas y el filtro por código). */
    @Headers("Prefer: return=representation")
    @PUT("Materiales")
    suspend fun reemplazarMaterial(@Query("MAT_Codigo") id: String, @Body material: MaterialDto): List<MaterialDto>

    // ---------- Existencias (bodega de cada obra) ----------

    @GET("Existencias?select=OBR_Codigo,MAT_Codigo,EXI_Minimo,Materiales(*)")
    suspend fun listarExistencias(@Query("OBR_Codigo") obraIds: String): List<ExistenciaDto>

    /** Upsert por (OBR_Codigo, MAT_Codigo): si ya existe, actualiza el mínimo. */
    @Headers("Prefer: resolution=merge-duplicates,return=minimal")
    @POST("Existencias?on_conflict=OBR_Codigo,MAT_Codigo")
    suspend fun asignarMaterial(@Body existencia: NuevaExistenciaDto): Response<Unit>

    @Headers("Prefer: return=representation")
    @DELETE("Existencias")
    suspend fun quitarMaterial(
        @Query("OBR_Codigo") obraId: String,
        @Query("MAT_Codigo") materialId: String
    ): List<ExistenciaDto>

    // ---------- Movimientos ----------

    @GET("Movimientos?select=*&order=MOV_Fecha.desc")
    suspend fun listarMovimientos(@Query("OBR_Codigo") obraIds: String): List<MovimientoDto>

    /** Envío idempotente: el MOV_Codigo (uuid) lo genera el teléfono; si ya existe, se ignora. */
    @Headers("Prefer: resolution=ignore-duplicates,return=minimal")
    @POST("Movimientos")
    suspend fun enviarMovimientos(@Body movimientos: List<MovimientoDto>): Response<Unit>

    @Headers("Prefer: return=representation")
    @DELETE("Movimientos")
    suspend fun eliminarMovimiento(@Query("MOV_Codigo") id: String): List<MovimientoDto>
}

/** Ayudantes para la sintaxis de filtros de PostgREST. */
object Filtro {
    fun eq(valor: Any) = "eq.$valor"
    fun enLista(valores: Collection<Any>) = "in.(${valores.joinToString(",")})"
}
