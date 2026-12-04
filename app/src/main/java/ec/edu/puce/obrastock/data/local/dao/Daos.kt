package ec.edu.puce.obrastock.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import ec.edu.puce.obrastock.data.local.entity.ExistenciaObraEntity
import ec.edu.puce.obrastock.data.local.entity.MaterialConStock
import ec.edu.puce.obrastock.data.local.entity.MaterialEntity
import ec.edu.puce.obrastock.data.local.entity.MovimientoEntity
import ec.edu.puce.obrastock.data.local.entity.ObraEntity
import kotlinx.coroutines.flow.Flow

/** SQLite en Android 8 admite como máximo 999 parámetros por consulta. */
private const val LOTE = 500

@Dao
abstract class ObraDao {
    @Query("SELECT * FROM Obras ORDER BY OBR_Nombre")
    abstract fun observarTodas(): Flow<List<ObraEntity>>

    @Query("SELECT OBR_IdLocal FROM Obras WHERE OBR_Codigo = :idRemoto")
    abstract suspend fun localIdDe(idRemoto: Long): Long?

    @Insert
    abstract suspend fun insertar(obra: ObraEntity): Long

    @Update
    abstract suspend fun actualizar(obra: ObraEntity)

    @Query("SELECT OBR_Codigo FROM Obras")
    abstract suspend fun idsRemotos(): List<Long>

    @Query("DELETE FROM Obras WHERE OBR_Codigo IN (:ids)")
    abstract suspend fun eliminar(ids: List<Long>)

    /** Deja en Room exactamente las obras que el servidor devolvió (las demás ya no son visibles). */
    @Transaction
    open suspend fun reemplazar(obras: List<ObraEntity>) {
        obras.forEach { o ->
            val localId = localIdDe(o.idRemoto)
            if (localId == null) insertar(o) else actualizar(o.copy(localId = localId))
        }
        val vigentes = obras.map { it.idRemoto }.toSet()
        idsRemotos().filterNot { it in vigentes }.chunked(LOTE).forEach { eliminar(it) }
    }

    @Query("DELETE FROM Obras")
    abstract suspend fun vaciar()
}

/** Existencias = Σ compras − Σ consumos de esa obra y ese material. */
private const val SELECT_MATERIAL_CON_STOCK = """
    SELECT e.OBR_Codigo, m.MAT_Codigo, m.MAT_Nombre, m.MAT_Categoria, m.MAT_Unidad,
           m.MAT_PrecioRefCentavos, m.MAT_CodigoBarras, e.EXI_Minimo,
           COALESCE((
               SELECT SUM(CASE WHEN mv.MOV_Tipo = 'COMPRA' THEN mv.MOV_Cantidad ELSE -mv.MOV_Cantidad END)
               FROM Movimientos mv
               WHERE mv.MAT_Codigo = m.MAT_Codigo AND mv.OBR_Codigo = e.OBR_Codigo
           ), 0) AS EXI_Existencias
    FROM Existencias e
    INNER JOIN Materiales m ON m.MAT_Codigo = e.MAT_Codigo
"""

@Dao
abstract class MaterialDao {
    @Query("$SELECT_MATERIAL_CON_STOCK WHERE e.OBR_Codigo = :obraId ORDER BY m.MAT_Nombre")
    abstract fun observarBodega(obraId: Long): Flow<List<MaterialConStock>>

    @Query("$SELECT_MATERIAL_CON_STOCK WHERE e.OBR_Codigo = :obraId AND m.MAT_Codigo = :materialId")
    abstract fun observarMaterialEnObra(obraId: Long, materialId: Long): Flow<MaterialConStock?>

    @Query("SELECT MAT_IdLocal FROM Materiales WHERE MAT_Codigo = :idRemoto")
    abstract suspend fun localIdDe(idRemoto: Long): Long?

    @Insert
    abstract suspend fun insertar(material: MaterialEntity): Long

    @Update
    abstract suspend fun actualizar(material: MaterialEntity)

    @Query("UPDATE Materiales SET MAT_PrecioRefCentavos = :precioCentavos WHERE MAT_Codigo = :materialId")
    abstract suspend fun actualizarPrecio(materialId: Long, precioCentavos: Long?)

    @Transaction
    open suspend fun guardar(materiales: List<MaterialEntity>) {
        materiales.forEach { m ->
            val localId = localIdDe(m.idRemoto)
            if (localId == null) insertar(m) else actualizar(m.copy(localId = localId))
        }
    }

    @Query("DELETE FROM Materiales")
    abstract suspend fun vaciar()
}

@Dao
abstract class ExistenciaDao {
    @Query("DELETE FROM Existencias WHERE OBR_Codigo IN (:obraIds)")
    abstract suspend fun eliminarDeObras(obraIds: List<Long>)

    @Insert
    abstract suspend fun insertar(existencias: List<ExistenciaObraEntity>)

    /** Reemplaza la configuración de bodega de esas obras por la del servidor. */
    @Transaction
    open suspend fun reemplazar(obraIds: List<Long>, existencias: List<ExistenciaObraEntity>) {
        obraIds.chunked(LOTE).forEach { eliminarDeObras(it) }
        insertar(existencias)
    }
}

@Dao
abstract class MovimientoDao {
    @Query("SELECT * FROM Movimientos WHERE OBR_Codigo = :obraId ORDER BY MOV_Fecha DESC")
    abstract fun observarPorObra(obraId: Long): Flow<List<MovimientoEntity>>

    @Query(
        """SELECT * FROM Movimientos
           WHERE OBR_Codigo = :obraId AND MAT_Codigo = :materialId
           ORDER BY MOV_Fecha DESC"""
    )
    abstract fun observarPorMaterial(obraId: Long, materialId: Long): Flow<List<MovimientoEntity>>

    @Query("SELECT COUNT(*) FROM Movimientos WHERE MOV_Sincronizado = 0")
    abstract fun contarPendientes(): Flow<Int>

    @Query("SELECT * FROM Movimientos WHERE MOV_Sincronizado = 0 ORDER BY MOV_Fecha")
    abstract suspend fun obtenerPendientes(): List<MovimientoEntity>

    @Insert
    abstract suspend fun insertar(movimiento: MovimientoEntity): Long

    @Update
    abstract suspend fun actualizar(movimiento: MovimientoEntity)

    @Query("SELECT MOV_IdLocal FROM Movimientos WHERE MOV_Codigo = :uuid")
    abstract suspend fun localIdDe(uuid: String): Long?

    @Query("UPDATE Movimientos SET MOV_Sincronizado = 1 WHERE MOV_Codigo IN (:uuids)")
    abstract suspend fun marcarSincronizados(uuids: List<String>)

    @Query("DELETE FROM Movimientos WHERE MOV_Codigo = :uuid")
    abstract suspend fun eliminar(uuid: String)

    @Query("DELETE FROM Movimientos WHERE MOV_Codigo IN (:uuids)")
    abstract suspend fun eliminarVarios(uuids: List<String>)

    @Query("SELECT MOV_Codigo FROM Movimientos WHERE MOV_Sincronizado = 1 AND OBR_Codigo = :obraId")
    abstract suspend fun uuidsSincronizados(obraId: Long): List<String>

    /**
     * Guarda lo que llegó del servidor y borra los movimientos ya sincronizados que el
     * servidor no devolvió (los eliminó un administrador). Los pendientes no se tocan.
     */
    @Transaction
    open suspend fun aplicarRemotos(obraIds: List<Long>, remotos: List<MovimientoEntity>) {
        remotos.forEach { m ->
            val localId = localIdDe(m.uuid)
            if (localId == null) insertar(m) else actualizar(m.copy(localId = localId))
        }
        val presentes = remotos.map { it.uuid }.toSet()
        obraIds.forEach { obraId ->
            uuidsSincronizados(obraId).filterNot { it in presentes }.chunked(LOTE).forEach { eliminarVarios(it) }
        }
    }

    @Query("DELETE FROM Movimientos")
    abstract suspend fun vaciar()
}
