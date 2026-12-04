package ec.edu.puce.obrastock.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ec.edu.puce.obrastock.data.local.entity.ExistenciaObraEntity
import ec.edu.puce.obrastock.data.local.entity.MaterialEntity
import ec.edu.puce.obrastock.data.local.entity.MovimientoEntity
import ec.edu.puce.obrastock.data.local.entity.ObraEntity
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room real (SQLite en memoria del emulador): llaves autogeneradas, Flow reactivo,
 * cálculo de existencias (Σ compras − Σ consumos) y la sincronización offline-first.
 */
@RunWith(AndroidJUnit4::class)
class DaosTest {

    private lateinit var db: ObraStockDatabase

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ObraStockDatabase::class.java
        ).build()
    }

    @After
    fun cerrar() = db.close()

    private fun movimiento(uuid: String, tipo: TipoMovimiento, cantidad: Double, sincronizado: Boolean = false) =
        MovimientoEntity(
            uuid = uuid, obraId = 2, materialId = 1, tipo = tipo, cantidad = cantidad,
            costoTotalCentavos = if (tipo == TipoMovimiento.COMPRA) 48_650 else null,
            proveedor = if (tipo == TipoMovimiento.COMPRA) "Ferretería El Constructor" else null,
            fecha = 1_796_000_000_000, textoFactura = null, registradoPor = "u-1", sincronizado = sincronizado
        )

    private suspend fun prepararBodega() {
        db.obraDao().reemplazar(listOf(ObraEntity(idRemoto = 2, nombre = "Casa Quito Norte", ubicacion = "Quito")))
        db.materialDao().guardar(listOf(MaterialEntity(idRemoto = 1, nombre = "Cemento", categoria = "Cemento", unidad = "sacos", precioReferenciaCentavos = 850, codigoBarras = "7861234500017")))
        db.existenciaDao().reemplazar(listOf(2), listOf(ExistenciaObraEntity(obraId = 2, materialId = 1, minimo = 20.0)))
    }

    @Test
    fun existenciasSonComprasMenosConsumosYElFlowReacciona() = runTest {
        prepararBodega()
        val bodega = db.materialDao().observarBodega(2)
        assertEquals(0.0, bodega.first().single().existencias, 0.0)

        db.movimientoDao().insertar(movimiento("a", TipoMovimiento.COMPRA, 40.0))
        db.movimientoDao().insertar(movimiento("b", TipoMovimiento.CONSUMO, 25.0))

        val cemento = bodega.first().single()
        assertEquals(15.0, cemento.existencias, 0.0)
        assertTrue("15 sacos con mínimo 20 es stock bajo", cemento.existencias <= cemento.minimo)
    }

    @Test
    fun llavesPrimariasAutogeneradas() = runTest {
        prepararBodega()
        val primera = db.movimientoDao().insertar(movimiento("a", TipoMovimiento.COMPRA, 1.0))
        val segunda = db.movimientoDao().insertar(movimiento("b", TipoMovimiento.COMPRA, 1.0))
        assertTrue(primera > 0 && segunda == primera + 1)
    }

    @Test
    fun pendientesSeMarcanAlSincronizar() = runTest {
        prepararBodega()
        db.movimientoDao().insertar(movimiento("a", TipoMovimiento.COMPRA, 40.0))
        db.movimientoDao().insertar(movimiento("b", TipoMovimiento.CONSUMO, 5.0))
        assertEquals(2, db.movimientoDao().contarPendientes().first())

        db.movimientoDao().marcarSincronizados(listOf("a", "b"))

        assertEquals(0, db.movimientoDao().contarPendientes().first())
    }

    @Test
    fun aplicarRemotosNoBorraLoPendienteYQuitaLoEliminadoEnElServidor() = runTest {
        prepararBodega()
        db.movimientoDao().insertar(movimiento("pendiente", TipoMovimiento.CONSUMO, 2.0, sincronizado = false))
        db.movimientoDao().insertar(movimiento("borrado-en-servidor", TipoMovimiento.COMPRA, 10.0, sincronizado = true))

        db.movimientoDao().aplicarRemotos(listOf(2), listOf(movimiento("nuevo-remoto", TipoMovimiento.COMPRA, 40.0, sincronizado = true)))

        val uuids = db.movimientoDao().observarPorObra(2).first().map { it.uuid }.toSet()
        assertEquals(setOf("pendiente", "nuevo-remoto"), uuids)
    }
}
