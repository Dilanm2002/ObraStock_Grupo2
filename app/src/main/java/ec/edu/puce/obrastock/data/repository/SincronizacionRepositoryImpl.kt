package ec.edu.puce.obrastock.data.repository

import ec.edu.puce.obrastock.data.local.SesionStore
import ec.edu.puce.obrastock.data.local.dao.ExistenciaDao
import ec.edu.puce.obrastock.data.local.dao.MaterialDao
import ec.edu.puce.obrastock.data.local.dao.MovimientoDao
import ec.edu.puce.obrastock.data.local.dao.ObraDao
import ec.edu.puce.obrastock.data.mapper.aDominio
import ec.edu.puce.obrastock.data.mapper.aDto
import ec.edu.puce.obrastock.data.mapper.aEntidad
import ec.edu.puce.obrastock.data.mapper.aPrecioReferencia
import ec.edu.puce.obrastock.data.remote.ErrorRemoto
import ec.edu.puce.obrastock.data.remote.Filtro
import ec.edu.puce.obrastock.data.remote.ObraStockApi
import ec.edu.puce.obrastock.data.remote.dto.ObraDto
import ec.edu.puce.obrastock.data.remote.llamarApi
import ec.edu.puce.obrastock.data.sync.ProgramadorSincronizacion
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.ResultadoSincronizacion
import ec.edu.puce.obrastock.domain.repository.SincronizacionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/**
 * Sincronización offline-first: Room es la fuente de verdad de la UI.
 *  1. POST de los movimientos registrados sin conexión.
 *  2. GET de obras, catálogo, bodega y movimientos visibles para el usuario (RLS) → Room.
 * La UI observa Flows de Room, así que se actualiza sola al terminar.
 */
class SincronizacionRepositoryImpl(
    private val api: ObraStockApi,
    private val sesion: SesionStore,
    private val obraDao: ObraDao,
    private val materialDao: MaterialDao,
    private val existenciaDao: ExistenciaDao,
    private val movimientoDao: MovimientoDao,
    private val programador: ProgramadorSincronizacion,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : SincronizacionRepository {

    private val candado = Mutex() // evita dos sincronizaciones a la vez (botón + WorkManager)

    override suspend fun sincronizar(): Result<ResultadoSincronizacion> = candado.withLock {
        llamarApi(io) {
            sesion.usuarioActual() ?: throw ErrorRemoto("No hay sesión iniciada")

            // El rol pudo cambiar: se vuelve a leer el perfil
            sesion.usuarioActual()?.let { u ->
                api.obtenerPerfil(Filtro.eq(u.id)).firstOrNull()?.let { sesion.guardarUsuario(it.aDominio()) }
            }

            val enviados = enviarPendientes()

            val obras = obrasConfirmadas()
            obraDao.reemplazar(obras.map { it.aEntidad() })
            materialDao.guardar(api.listarMateriales().map { it.aEntidad() })

            val ids = obras.map { it.id }
            var recibidos = 0
            if (ids.isNotEmpty()) {
                val filtro = Filtro.enLista(ids)
                existenciaDao.reemplazar(ids, api.listarExistencias(filtro).map { it.aEntidad() })
                val movimientos = api.listarMovimientos(filtro)
                movimientoDao.aplicarRemotos(ids, movimientos.map { it.aEntidad() })
                recibidos = movimientos.size
            }
            ResultadoSincronizacion(enviados = enviados, obras = obras.size, movimientosRecibidos = recibidos)
        }
    }

    /**
     * Obras visibles para el usuario. Si el servidor responde una lista vacía pero el
     * teléfono tiene obras guardadas, puede ser un fallo momentáneo (por ejemplo, justo
     * mientras se actualizan los datos): se vuelve a preguntar antes de borrarlas.
     * Solo si el servidor confirma la lista vacía se quitan (el admin lo desasignó).
     */
    private suspend fun obrasConfirmadas(): List<ObraDto> {
        val primera = api.listarObras()
        if (primera.isNotEmpty() || obraDao.idsRemotos().isEmpty()) return primera
        repeat(REINTENTOS_LISTA_VACIA) {
            delay(ESPERA_REINTENTO_MS)
            val otra = api.listarObras()
            if (otra.isNotEmpty()) return otra
        }
        return primera
    }

    /**
     * Envía en lote. Si el servidor rechaza el lote (por ejemplo, a alguien le quitaron
     * una obra), se reintenta uno por uno y se descartan solo los rechazados.
     */
    private suspend fun enviarPendientes(): Int {
        val pendientes = movimientoDao.obtenerPendientes()
        if (pendientes.isEmpty()) return 0
        val lote = api.enviarMovimientos(pendientes.map { it.aDto() })
        if (lote.isSuccessful) {
            movimientoDao.marcarSincronizados(pendientes.map { it.uuid })
            return pendientes.size
        }
        if (lote.code() == 401 || lote.code() >= 500) throw HttpException(lote)

        var enviados = 0
        pendientes.forEach { m ->
            val r = api.enviarMovimientos(listOf(m.aDto()))
            when {
                r.isSuccessful -> { movimientoDao.marcarSincronizados(listOf(m.uuid)); enviados++ }
                r.code() in 400..499 -> movimientoDao.eliminar(m.uuid) // rechazado por permisos/reglas
                else -> throw HttpException(r)
            }
        }
        return enviados
    }

    override suspend fun obtenerPrecioReferencia(materialId: Long): Result<PrecioReferencia> = llamarApi(io) {
        val dto = api.obtenerMaterial(Filtro.eq(materialId)).firstOrNull()
            ?: throw ErrorRemoto("El material ya no existe en el servidor")
        materialDao.actualizarPrecio(dto.id, dto.precioReferenciaCentavos)
        dto.aPrecioReferencia()
    }

    override suspend fun eliminarMovimiento(movimiento: Movimiento): Result<Unit> = llamarApi(io) {
        if (movimiento.sincronizado) {
            val borrados = api.eliminarMovimiento(Filtro.eq(movimiento.uuid))
            // RLS no devuelve error: simplemente no borra nada si no hay permiso
            if (borrados.isEmpty()) throw ErrorRemoto("Tu rol no tiene permiso para eliminar movimientos.")
        }
        movimientoDao.eliminar(movimiento.uuid)
    }

    override fun programarSincronizacion() = programador.programar()

    private companion object {
        const val REINTENTOS_LISTA_VACIA = 2
        const val ESPERA_REINTENTO_MS = 1_500L
    }
}
