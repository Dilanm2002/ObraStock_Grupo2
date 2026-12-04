package ec.edu.puce.obrastock.data.repository

import ec.edu.puce.obrastock.data.local.SesionStore
import ec.edu.puce.obrastock.data.local.dao.MaterialDao
import ec.edu.puce.obrastock.data.local.dao.MovimientoDao
import ec.edu.puce.obrastock.data.local.dao.ObraDao
import ec.edu.puce.obrastock.data.mapper.aDominio
import ec.edu.puce.obrastock.data.mapper.aEntidad
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.ObraRepository
import ec.edu.puce.obrastock.domain.repository.PreferenciasRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PreferenciasRepositoryImpl(private val sesion: SesionStore) : PreferenciasRepository {
    override val colorDinamico: Flow<Boolean> = sesion.colorDinamico
    override suspend fun cambiarColorDinamico(activo: Boolean) = sesion.guardarColorDinamico(activo)
}

class ObraRepositoryImpl(
    private val obraDao: ObraDao,
    private val sesion: SesionStore,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ObraRepository {

    override fun observarObras(): Flow<List<Obra>> =
        obraDao.observarTodas().map { lista -> lista.map { it.aDominio() } }.flowOn(io)

    /** La obra elegida se guarda en DataStore; si ya no está disponible, se usa la primera. */
    override fun observarObraActiva(): Flow<Obra?> =
        combine(observarObras(), sesion.obraActivaId) { obras, id ->
            obras.firstOrNull { it.id == id } ?: obras.firstOrNull()
        }

    override suspend fun seleccionarObra(obraId: Long) = sesion.seleccionarObra(obraId)
}

class InventarioRepositoryImpl(
    private val materialDao: MaterialDao,
    private val movimientoDao: MovimientoDao,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : InventarioRepository {

    override fun observarBodega(obraId: Long): Flow<List<MaterialEnBodega>> =
        materialDao.observarBodega(obraId).map { lista -> lista.map { it.aDominio() } }.flowOn(io)

    override fun observarMaterialEnBodega(obraId: Long, materialId: Long): Flow<MaterialEnBodega?> =
        materialDao.observarMaterialEnObra(obraId, materialId).map { it?.aDominio() }.flowOn(io)

    override fun observarMovimientosDeObra(obraId: Long): Flow<List<Movimiento>> =
        movimientoDao.observarPorObra(obraId).map { lista -> lista.map { it.aDominio() } }.flowOn(io)

    override fun observarMovimientosDeMaterial(obraId: Long, materialId: Long): Flow<List<Movimiento>> =
        movimientoDao.observarPorMaterial(obraId, materialId)
            .map { lista -> lista.map { it.aDominio() } }
            .flowOn(io)

    override fun contarPendientes(): Flow<Int> = movimientoDao.contarPendientes().flowOn(io)

    override suspend fun registrarMovimiento(movimiento: Movimiento): Long = withContext(io) {
        movimientoDao.insertar(movimiento.copy(sincronizado = false).aEntidad())
    }
}
