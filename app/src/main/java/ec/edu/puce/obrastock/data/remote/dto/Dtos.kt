package ec.edu.puce.obrastock.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * JSON de la API REST (Neon Data API, compatible con PostgREST) y de Neon Auth.
 * Los nombres siguen las columnas de servidor/esquema.sql (prefijo = seudónimo de la tabla).
 * Los campos con valor por defecto no se envían (encodeDefaults = false), así el
 * servidor genera los ids y las fechas.
 */

// ---------- Autenticación (Neon Auth / Better Auth) ----------

@Serializable
data class CredencialesDto(val email: String, val password: String)

@Serializable
data class CrearCuentaDto(val email: String, val password: String, val name: String)

@Serializable
data class UsuarioAuthDto(val id: String, val email: String? = null, val name: String? = null)

/** Respuesta de /sign-in/email y /sign-up/email (la cookie de sesión llega en Set-Cookie). */
@Serializable
data class SesionDto(
    val token: String? = null,
    val user: UsuarioAuthDto? = null
)

// ---------- Tablas (atributos con el seudónimo de su tabla) ----------

/** Usuarios (USU) */
@Serializable
data class NuevoPerfilDto(
    @SerialName("USU_Codigo") val id: String,
    @SerialName("USU_Nombre") val nombre: String,
    @SerialName("USU_Correo") val email: String
)

@Serializable
data class PerfilDto(
    @SerialName("USU_Codigo") val id: String,
    @SerialName("USU_Nombre") val nombre: String,
    @SerialName("USU_Correo") val email: String,
    @SerialName("USU_Rol") val rol: String
)

@Serializable
data class CambioRolDto(@SerialName("USU_Rol") val rol: String)

/** Obras (OBR) */
@Serializable
data class ObraDto(
    @SerialName("OBR_Codigo") val id: Long,
    @SerialName("OBR_Nombre") val nombre: String,
    @SerialName("OBR_Ubicacion") val ubicacion: String
)

@Serializable
data class NuevaObraDto(
    @SerialName("OBR_Nombre") val nombre: String,
    @SerialName("OBR_Ubicacion") val ubicacion: String
)

/** Asignaciones (ASI): usuario ↔ obra */
@Serializable
data class MiembroDto(
    @SerialName("OBR_Codigo") val obraId: Long,
    @SerialName("USU_Codigo") val usuarioId: String,
    @SerialName("Usuarios") val usuario: PerfilDto? = null   // recurso embebido: ?select=*,Usuarios(*)
)

@Serializable
data class NuevoMiembroDto(
    @SerialName("OBR_Codigo") val obraId: Long,
    @SerialName("USU_Codigo") val usuarioId: String
)

/** Materiales (MAT). Fila completa: PUT exige enviar todas las columnas. */
@Serializable
data class MaterialDto(
    @SerialName("MAT_Codigo") val id: Long,
    @SerialName("MAT_Nombre") val nombre: String,
    @SerialName("MAT_Categoria") val categoria: String,
    @SerialName("MAT_Unidad") val unidad: String,
    @SerialName("MAT_PrecioRefCentavos") val precioReferenciaCentavos: Long?,
    @SerialName("MAT_CodigoBarras") val codigoBarras: String?,
    @SerialName("MAT_FechaActualizacion") val actualizadoEn: String
)

@Serializable
data class NuevoMaterialDto(
    @SerialName("MAT_Nombre") val nombre: String,
    @SerialName("MAT_Categoria") val categoria: String,
    @SerialName("MAT_Unidad") val unidad: String,
    @SerialName("MAT_PrecioRefCentavos") val precioReferenciaCentavos: Long?,
    @SerialName("MAT_CodigoBarras") val codigoBarras: String?
)

/** Existencias (EXI) */
@Serializable
data class ExistenciaDto(
    @SerialName("OBR_Codigo") val obraId: Long,
    @SerialName("MAT_Codigo") val materialId: Long,
    @SerialName("EXI_Minimo") val minimo: Double,
    @SerialName("Materiales") val materiales: MaterialDto? = null   // recurso embebido: ?select=*,Materiales(*)
)

@Serializable
data class NuevaExistenciaDto(
    @SerialName("OBR_Codigo") val obraId: Long,
    @SerialName("MAT_Codigo") val materialId: Long,
    @SerialName("EXI_Minimo") val minimo: Double
)

/** Movimientos (MOV) */
@Serializable
data class MovimientoDto(
    @SerialName("MOV_Codigo") val id: String,
    @SerialName("OBR_Codigo") val obraId: Long,
    @SerialName("MAT_Codigo") val materialId: Long,
    @SerialName("MOV_Tipo") val tipo: String,
    @SerialName("MOV_Cantidad") val cantidad: Double,
    @SerialName("MOV_CostoTotalCentavos") val costoTotalCentavos: Long?,
    @SerialName("MOV_Proveedor") val proveedor: String?,
    @SerialName("MOV_Fecha") val fecha: Long,
    @SerialName("MOV_TextoFactura") val textoFactura: String?,
    @SerialName("USU_Codigo") val registradoPor: String
)
