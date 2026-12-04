package ec.edu.puce.obrastock.data.repository

import ec.edu.puce.obrastock.data.mapper.aDominio
import ec.edu.puce.obrastock.data.remote.ErrorRemoto
import ec.edu.puce.obrastock.data.remote.Filtro
import ec.edu.puce.obrastock.data.remote.ObraStockApi
import ec.edu.puce.obrastock.data.remote.dto.CambioRolDto
import ec.edu.puce.obrastock.data.remote.dto.MaterialDto
import ec.edu.puce.obrastock.data.remote.dto.NuevaExistenciaDto
import ec.edu.puce.obrastock.data.remote.dto.NuevaObraDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoMaterialDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoMiembroDto
import ec.edu.puce.obrastock.data.remote.llamarApi
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MiembroObra
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.Usuario
import ec.edu.puce.obrastock.domain.repository.AdminRepository
import ec.edu.puce.obrastock.domain.repository.SincronizacionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import retrofit2.HttpException
import java.time.Instant

/**
 * Operaciones del administrador directamente contra el servidor.
 * Después de cada cambio se sincroniza Room para que Bodega y Resumen lo reflejen.
 * Si quien llama no es administrador, el servidor (RLS) rechaza o ignora la operación.
 */
class AdminRepositoryImpl(
    private val api: ObraStockApi,
    private val sincronizacion: SincronizacionRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AdminRepository {

    private val sinPermiso = "Tu rol no tiene permiso para esta acción."

    override suspend fun listarUsuarios(): Result<List<Usuario>> = llamarApi(io) {
        api.listarPerfiles().map { it.aDominio() }
    }

    override suspend fun cambiarRol(usuarioId: String, rol: Rol): Result<Unit> = llamarApi(io) {
        if (api.cambiarRol(Filtro.eq(usuarioId), CambioRolDto(rol.name)).isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    override suspend fun listarObras(): Result<List<Obra>> = llamarApi(io) {
        api.listarObras().map { it.aDominio() }
    }

    override suspend fun crearObra(nombre: String, ubicacion: String): Result<Obra> = cambiarYSincronizar {
        api.crearObra(NuevaObraDto(nombre.trim(), ubicacion.trim())).firstOrNull()?.aDominio()
            ?: throw ErrorRemoto(sinPermiso)
    }

    override suspend fun actualizarObra(obra: Obra): Result<Unit> = cambiarYSincronizar {
        val r = api.actualizarObra(Filtro.eq(obra.id), NuevaObraDto(obra.nombre.trim(), obra.ubicacion.trim()))
        if (r.isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    override suspend fun eliminarObra(obraId: Long): Result<Unit> = cambiarYSincronizar {
        if (api.eliminarObra(Filtro.eq(obraId)).isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    override suspend fun listarMiembros(obraId: Long): Result<List<MiembroObra>> = llamarApi(io) {
        api.listarMiembros(Filtro.eq(obraId)).mapNotNull { m ->
            m.usuario?.let { MiembroObra(obraId = m.obraId, usuario = it.aDominio()) }
        }.sortedBy { it.usuario.nombre }
    }

    override suspend fun agregarMiembro(obraId: Long, usuarioId: String): Result<Unit> = llamarApi(io) {
        val r = api.agregarMiembro(NuevoMiembroDto(obraId, usuarioId))
        if (!r.isSuccessful) throw HttpException(r)
    }

    override suspend fun quitarMiembro(obraId: Long, usuarioId: String): Result<Unit> = llamarApi(io) {
        if (api.quitarMiembro(Filtro.eq(obraId), Filtro.eq(usuarioId)).isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    override suspend fun listarCatalogo(): Result<List<Material>> = llamarApi(io) {
        api.listarMateriales().map { it.aDominio() }
    }

    override suspend fun crearMaterial(material: Material): Result<Material> = cambiarYSincronizar {
        api.crearMaterial(
            NuevoMaterialDto(
                nombre = material.nombre.trim(),
                categoria = material.categoria.trim(),
                unidad = material.unidad.trim(),
                precioReferenciaCentavos = material.precioReferenciaCentavos,
                codigoBarras = material.codigoBarras?.trim()?.ifBlank { null }
            )
        ).firstOrNull()?.aDominio() ?: throw ErrorRemoto(sinPermiso)
    }

    /** PUT: reemplaza la fila completa del material. */
    override suspend fun actualizarMaterial(material: Material): Result<Unit> = cambiarYSincronizar {
        val r = api.reemplazarMaterial(
            Filtro.eq(material.id),
            MaterialDto(
                id = material.id,
                nombre = material.nombre.trim(),
                categoria = material.categoria.trim(),
                unidad = material.unidad.trim(),
                precioReferenciaCentavos = material.precioReferenciaCentavos,
                codigoBarras = material.codigoBarras?.trim()?.ifBlank { null },
                actualizadoEn = Instant.now().toString()
            )
        )
        if (r.isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    override suspend fun listarMaterialesDeObra(obraId: Long): Result<List<Pair<Material, Double>>> =
        llamarApi(io) {
            api.listarExistencias(Filtro.eq(obraId))
                .mapNotNull { e -> e.materiales?.let { it.aDominio() to e.minimo } }
                .sortedBy { it.first.nombre }
        }

    override suspend fun asignarMaterial(obraId: Long, materialId: Long, minimo: Double): Result<Unit> =
        cambiarYSincronizar {
            val r = api.asignarMaterial(NuevaExistenciaDto(obraId, materialId, minimo))
            if (!r.isSuccessful) throw HttpException(r)
        }

    override suspend fun quitarMaterial(obraId: Long, materialId: Long): Result<Unit> = cambiarYSincronizar {
        if (api.quitarMaterial(Filtro.eq(obraId), Filtro.eq(materialId)).isEmpty()) throw ErrorRemoto(sinPermiso)
    }

    private suspend fun <T> cambiarYSincronizar(bloque: suspend () -> T): Result<T> =
        llamarApi(io, bloque).onSuccess { sincronizacion.sincronizar() }
}
