package ec.edu.puce.obrastock.ui.registro

import androidx.lifecycle.SavedStateHandle
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.MiembroObra
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.ResultadoSincronizacion
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.model.Usuario
import ec.edu.puce.obrastock.domain.repository.AdminRepository
import ec.edu.puce.obrastock.domain.repository.AuthRepository
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.ObraRepository
import ec.edu.puce.obrastock.domain.repository.SincronizacionRepository
import ec.edu.puce.obrastock.domain.usecase.ExtraerDatosFacturaUseCase
import ec.edu.puce.obrastock.domain.usecase.RegistrarMovimientoUseCase
import ec.edu.puce.obrastock.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/**
 * Pruebas del formulario ultra-resiliente de Registro (ViewModel + SavedStateHandle).
 * Usan repositorios falsos en memoria: no necesitan emulador, red ni base de datos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RegistroViewModelTest {

    private val obra = Obra(id = 1, nombre = "Casa Quito Norte", ubicacion = "Quito")
    private val cemento = Material(id = 10, nombre = "Cemento", categoria = "Cemento", unidad = "sacos", codigoBarras = "7861234500011")
    private val arena = Material(id = 11, nombre = "Arena", categoria = "Áridos", unidad = "m³")
    private val bodega = listOf(
        MaterialEnBodega(cemento, obraId = 1, existencias = 40.0, minimo = 20.0),
        MaterialEnBodega(arena, obraId = 1, existencias = 5.0, minimo = 2.0)
    )
    private val bodeguero = Usuario("u-1", "Ana", "ana@obra.ec", Rol.BODEGUERO)

    private val usuario = MutableStateFlow<Usuario?>(bodeguero)
    private val guardados = mutableListOf<Movimiento>()
    private var sincronizacionesProgramadas = 0

    private val obras = object : ObraRepository {
        override fun observarObras(): Flow<List<Obra>> = flowOf(listOf(obra))
        override fun observarObraActiva(): Flow<Obra?> = flowOf(obra)
        override suspend fun seleccionarObra(obraId: Long) = Unit
    }

    private val inventario = object : InventarioRepository {
        override fun observarBodega(obraId: Long): Flow<List<MaterialEnBodega>> = flowOf(bodega)
        override fun observarMaterialEnBodega(obraId: Long, materialId: Long): Flow<MaterialEnBodega?> =
            flowOf(bodega.firstOrNull { it.material.id == materialId })
        override fun observarMovimientosDeObra(obraId: Long): Flow<List<Movimiento>> = flowOf(emptyList())
        override fun observarMovimientosDeMaterial(obraId: Long, materialId: Long): Flow<List<Movimiento>> = flowOf(emptyList())
        override fun contarPendientes(): Flow<Int> = flowOf(0)
        override suspend fun registrarMovimiento(movimiento: Movimiento): Long {
            guardados += movimiento
            return guardados.size.toLong()
        }
    }

    private val auth = object : AuthRepository {
        override val usuario: Flow<Usuario?> = this@RegistroViewModelTest.usuario
        override suspend fun iniciarSesion(email: String, password: String) = Result.success(bodeguero)
        override suspend fun crearCuenta(nombre: String, email: String, password: String) = Result.success<Usuario?>(bodeguero)
        override suspend fun refrescarPerfil() = Result.success(bodeguero)
        override suspend fun cerrarSesion() = Unit
    }

    private val creados = mutableListOf<Pair<Material, Double>>()

    private val admin = object : AdminRepository {
        override suspend fun listarUsuarios() = Result.success(emptyList<Usuario>())
        override suspend fun cambiarRol(usuarioId: String, rol: Rol) = Result.success(Unit)
        override suspend fun listarObras() = Result.success(listOf(obra))
        override suspend fun crearObra(nombre: String, ubicacion: String) = Result.success(obra)
        override suspend fun actualizarObra(obra: Obra) = Result.success(Unit)
        override suspend fun eliminarObra(obraId: Long) = Result.success(Unit)
        override suspend fun listarMiembros(obraId: Long) = Result.success(emptyList<MiembroObra>())
        override suspend fun agregarMiembro(obraId: Long, usuarioId: String) = Result.success(Unit)
        override suspend fun quitarMiembro(obraId: Long, usuarioId: String) = Result.success(Unit)
        override suspend fun listarCatalogo() = Result.success(emptyList<Material>())
        override suspend fun crearMaterial(material: Material) = Result.success(material.copy(id = 99))
        override suspend fun actualizarMaterial(material: Material) = Result.success(Unit)
        override suspend fun listarMaterialesDeObra(obraId: Long) = Result.success(emptyList<Pair<Material, Double>>())
        override suspend fun asignarMaterial(obraId: Long, materialId: Long, minimo: Double): Result<Unit> {
            creados += Material(materialId, "", "", "") to minimo
            return Result.success(Unit)
        }
        override suspend fun quitarMaterial(obraId: Long, materialId: Long) = Result.success(Unit)
    }

    private val sincronizacion = object : SincronizacionRepository {
        override suspend fun sincronizar() = Result.success(ResultadoSincronizacion(0, 0, 0))
        override suspend fun obtenerPrecioReferencia(materialId: Long) =
            Result.success(PrecioReferencia(materialId, "", null, ""))
        override suspend fun eliminarMovimiento(movimiento: Movimiento) = Result.success(Unit)
        override fun programarSincronizacion() { sincronizacionesProgramadas++ }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun crearViewModel(handle: SavedStateHandle = SavedStateHandle()) = RegistroViewModel(
        savedStateHandle = handle,
        obraRepository = obras,
        inventarioRepository = inventario,
        authRepository = auth,
        sincronizacion = sincronizacion,
        admin = admin,
        registrarMovimiento = RegistrarMovimientoUseCase(inventario),
        extraerDatosFactura = ExtraerDatosFacturaUseCase(ZoneOffset.UTC)
    )

    /** Copia lo que Android guardaría en el Bundle antes de matar el proceso. */
    private fun SavedStateHandle.copiaDelBundle() =
        SavedStateHandle(keys().associateWith { get<Any?>(it) })

    @Test
    fun `el formulario sobrevive a la muerte del proceso`() = runTest {
        val handle = SavedStateHandle()
        val antes = crearViewModel(handle)
        antes.onMaterialChange(10)
        antes.onCantidadChange("40")
        antes.onCostoChange("486,50")
        antes.onProveedorChange("Ferretería El Constructor")
        antes.abrirCamara(ModoCamara.FACTURA)

        // El sistema destruye el proceso: se crea un ViewModel nuevo con el estado restaurado
        val despues = crearViewModel(handle.copiaDelBundle())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { despues.uiState.collect {} }

        assertEquals("40", despues.cantidad.value)
        assertEquals("486,50", despues.costoTotal.value)
        assertEquals("Ferretería El Constructor", despues.proveedor.value)
        assertEquals(ModoCamara.FACTURA, despues.modoCamara.value)
        assertEquals(10L, despues.uiState.first { it.obra != null }.formulario.materialId)
    }

    @Test
    fun `solo se aceptan numeros al escribir la cantidad`() = runTest {
        val vm = crearViewModel()
        vm.onCantidadChange("12a.5.3")
        assertEquals("12,53", vm.cantidad.value)
        vm.onCantidadChange("abc")
        assertEquals("", vm.cantidad.value)
    }

    @Test
    fun `un valor mal escrito se marca en tiempo real`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.onMaterialChange(10)
        vm.onCantidadChange("0")
        val estado = vm.uiState.first { it.obra != null }
        assertNotNull("La cantidad 0 debe mostrar error sin esperar a guardar", estado.errores.cantidad)
        assertNull("Un campo vacío no se marca antes del primer intento", estado.errores.proveedor)
    }

    @Test
    fun `una compra valida se guarda en Room y programa la sincronizacion`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.onMaterialChange(10)
        vm.onTipoChange(TipoMovimiento.COMPRA)
        vm.onCantidadChange("40")
        vm.onCostoChange("486,50")
        vm.onProveedorChange("Ferretería El Constructor")

        vm.guardar()

        val estado = vm.uiState.first { it.guardado is UiState.Success }
        assertTrue(estado.guardado is UiState.Success)
        assertEquals(1, guardados.size)
        with(guardados.single()) {
            assertEquals(10L, materialId)
            assertEquals(40.0, cantidad, 0.0)
            assertEquals(48_650L, costoTotalCentavos)
            assertEquals("u-1", registradoPor)
        }
        assertEquals(1, sincronizacionesProgramadas)
    }

    @Test
    fun `con datos incompletos no se guarda nada`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.guardar()
        val estado = vm.uiState.first { it.errores.material != null }
        assertNotNull(estado.errores.material)
        assertTrue(guardados.isEmpty())
    }

    @Test
    fun `los datos que lee la IA llenan el formulario`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.deteccionFactura.collect {} }
        vm.abrirCamara(ModoCamara.FACTURA)
        vm.onLineasReconocidas(
            listOf("FERRETERIA EL CONSTRUCTOR", "R.U.C.: 1792345678001", "Fecha Emisión: 12/10/2026", "VALOR TOTAL", "486,50")
        )
        // La IA interpreta el texto en Dispatchers.Default (hilo real): se espera en tiempo real
        withContext(Dispatchers.Default) { withTimeout(5_000) { vm.deteccionFactura.first { it != null } } }

        vm.usarDatosFactura()

        assertEquals("FERRETERIA EL CONSTRUCTOR", vm.proveedor.value)
        assertEquals("486,50", vm.costoTotal.value)
        assertEquals(ModoCamara.APAGADA, vm.modoCamara.value)
    }

    @Test
    fun `el codigo de barras selecciona el material`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.first { it.materiales.isNotEmpty() }
        vm.abrirCamara(ModoCamara.CODIGO)

        vm.onCodigoDetectado("7861234500011")

        assertEquals(10L, vm.uiState.first { it.formulario.materialId != null }.formulario.materialId)
        assertEquals("Material identificado: Cemento", vm.aviso.value)
    }

    @Test
    fun `el maestro de obra registra compras y consumos pero no crea materiales`() = runTest {
        usuario.value = bodeguero.copy(rol = Rol.MAESTRO_OBRA)
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.onTipoChange(TipoMovimiento.COMPRA)
        val estado = vm.uiState.first { it.usuario != null }
        assertEquals(TipoMovimiento.COMPRA, estado.formulario.tipo)
        assertEquals(listOf(TipoMovimiento.COMPRA, TipoMovimiento.CONSUMO), estado.tiposPermitidos)
        assertFalse(estado.puedeCrearMaterial)
    }

    @Test
    fun `el administrador agrega un material nuevo y queda elegido`() = runTest {
        usuario.value = bodeguero.copy(rol = Rol.ADMINISTRADOR)
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertTrue(vm.uiState.first { it.usuario != null }.puedeCrearMaterial)

        vm.crearMaterial(Material(0, "Malla electrosoldada", "Acero", "u"), minimo = 10.0)

        assertEquals(listOf(99L to 10.0), creados.map { it.first.id to it.second })
        assertEquals(99L, vm.uiState.first { it.formulario.materialId == 99L }.formulario.materialId)
        assertEquals("Malla electrosoldada agregado al catálogo y a esta obra", vm.aviso.value)
    }

    @Test
    fun `el bodeguero tambien puede agregar materiales`() = runTest {
        val vm = crearViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertTrue(vm.uiState.first { it.usuario != null }.puedeCrearMaterial)
    }
}
