package ec.edu.puce.obrastock.domain

import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.usecase.EntradaMovimiento
import ec.edu.puce.obrastock.domain.usecase.RegistrarMovimientoUseCase
import ec.edu.puce.obrastock.domain.usecase.ResultadoValidacion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la validación del formulario: Kotlin puro, sin emulador. */
class RegistrarMovimientoUseCaseTest {

    private val repoFalso = object : InventarioRepository {
        override fun observarBodega(obraId: Long): Flow<List<MaterialEnBodega>> = emptyFlow()
        override fun observarMaterialEnBodega(obraId: Long, materialId: Long): Flow<MaterialEnBodega?> = emptyFlow()
        override fun observarMovimientosDeObra(obraId: Long): Flow<List<Movimiento>> = emptyFlow()
        override fun observarMovimientosDeMaterial(obraId: Long, materialId: Long): Flow<List<Movimiento>> = emptyFlow()
        override fun contarPendientes(): Flow<Int> = emptyFlow()
        override suspend fun registrarMovimiento(movimiento: Movimiento): Long = 1
    }

    private val useCase = RegistrarMovimientoUseCase(repoFalso)

    private fun entrada(
        tipo: TipoMovimiento = TipoMovimiento.COMPRA,
        cantidad: String = "40",
        costo: String = "486,50",
        proveedor: String = "Ferretería El Constructor",
        existencias: Double = 10.0,
        rol: Rol = Rol.BODEGUERO
    ) = EntradaMovimiento(
        obraId = 1, materialId = 1, tipo = tipo,
        cantidadTexto = cantidad, costoTotalTexto = costo, proveedor = proveedor,
        existenciasDisponibles = existencias, fecha = 0,
        rol = rol, usuarioId = "u1"
    )

    @Test
    fun `compra valida convierte el total a centavos`() {
        val resultado = useCase.validar(entrada())
        assertTrue(resultado is ResultadoValidacion.Valido)
        assertEquals(48_650L, (resultado as ResultadoValidacion.Valido).movimiento.costoTotalCentavos)
    }

    @Test
    fun `cantidad no numerica marca error`() {
        val resultado = useCase.validar(entrada(cantidad = "4a")) as ResultadoValidacion.Invalido
        assertNotNull(resultado.errores.cantidad)
    }

    @Test
    fun `consumo mayor a las existencias se rechaza`() {
        val resultado = useCase.validar(
            entrada(tipo = TipoMovimiento.CONSUMO, cantidad = "12", existencias = 3.0)
        ) as ResultadoValidacion.Invalido
        assertNotNull(resultado.errores.cantidad)
    }

    @Test
    fun `consumo no exige costo ni proveedor`() {
        val resultado = useCase.validar(
            entrada(tipo = TipoMovimiento.CONSUMO, cantidad = "2", costo = "", proveedor = "")
        ) as ResultadoValidacion.Valido
        assertNull(resultado.movimiento.costoTotalCentavos)
        assertNull(resultado.movimiento.proveedor)
    }

    @Test
    fun `maestro de obra tambien registra compras`() {
        // Según los perfiles del proyecto, el maestro "compra y usa material a diario"
        val resultado = useCase.validar(entrada(rol = Rol.MAESTRO_OBRA))
        assertTrue(resultado is ResultadoValidacion.Valido)
    }

    @Test
    fun `maestro de obra si puede registrar consumos`() {
        val resultado = useCase.validar(
            entrada(tipo = TipoMovimiento.CONSUMO, cantidad = "2", costo = "", proveedor = "", rol = Rol.MAESTRO_OBRA)
        )
        assertTrue(resultado is ResultadoValidacion.Valido)
        assertEquals("u1", (resultado as ResultadoValidacion.Valido).movimiento.registradoPor)
    }
}
