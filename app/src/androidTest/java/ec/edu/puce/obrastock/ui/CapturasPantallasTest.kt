package ec.edu.puce.obrastock.ui

import android.graphics.Bitmap
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ec.edu.puce.obrastock.domain.model.DatosFactura
import ec.edu.puce.obrastock.domain.model.GastoPorMaterial
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.ResumenGastos
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.model.Usuario
import ec.edu.puce.obrastock.ui.admin.AdminContent
import ec.edu.puce.obrastock.ui.admin.PestanaAdmin
import ec.edu.puce.obrastock.ui.ajustes.AjustesContent
import ec.edu.puce.obrastock.ui.auth.ErroresLogin
import ec.edu.puce.obrastock.ui.auth.LoginContent
import ec.edu.puce.obrastock.ui.bodega.BodegaContent
import ec.edu.puce.obrastock.ui.bodega.BodegaUiState
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.detalle.DetalleMaterialContent
import ec.edu.puce.obrastock.ui.historial.HistorialContent
import ec.edu.puce.obrastock.ui.historial.HistorialUiState
import ec.edu.puce.obrastock.ui.historial.MovimientoConMaterial
import ec.edu.puce.obrastock.ui.registro.FormularioRegistro
import ec.edu.puce.obrastock.ui.registro.ModoCamara
import ec.edu.puce.obrastock.ui.registro.RegistroContent
import ec.edu.puce.obrastock.ui.registro.RegistroUiState
import ec.edu.puce.obrastock.ui.resumen.ResumenContent
import ec.edu.puce.obrastock.ui.resumen.ResumenUiState
import ec.edu.puce.obrastock.ui.theme.ObraStockTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.YearMonth

/**
 * Renderiza cada pantalla Stateless con datos de ejemplo y guarda una captura PNG.
 * Sirve para revisar el diseño y para el informe, sin iniciar sesión ni tocar el servidor.
 * Las capturas quedan en /sdcard/Android/data/ec.edu.puce.obrastock/files/capturas/.
 */
@RunWith(AndroidJUnit4::class)
class CapturasPantallasTest {

    @get:Rule val regla = createComposeRule()

    private val obra = Obra(2, "Casa Quito Norte", "Av. 6 de Diciembre y Bellavista")
    private val materiales = listOf(
        MaterialEnBodega(Material(1, "Cemento Holcim 50 kg", "Cemento", "sacos", 850, "7861234500017"), 2, 15.0, 20.0),
        MaterialEnBodega(Material(2, "Arena fina", "Áridos", "m³", 2_100), 2, 6.0, 2.0),
        MaterialEnBodega(Material(3, "Varilla corrugada 12 mm", "Acero", "u", 980), 2, 120.0, 40.0),
        MaterialEnBodega(Material(4, "Bloque de 15 cm", "Mampostería", "u", 45), 2, 340.0, 100.0),
        MaterialEnBodega(Material(5, "Pintura látex blanca", "Acabados", "gal", 1_850), 2, 3.0, 4.0)
    )
    private val bodeguero = Usuario("u-1", "Dilan Mena", "dilan.mena@obrastock.dev", Rol.ADMINISTRADOR)
    private val ahora = System.currentTimeMillis()
    private val movimientos = listOf(
        Movimiento(1, "a", 2, 1, TipoMovimiento.COMPRA, 40.0, 48_650, "Ferretería El Constructor", ahora - 86_400_000, sincronizado = true),
        Movimiento(2, "b", 2, 1, TipoMovimiento.CONSUMO, 25.0, null, null, ahora - 3_600_000, sincronizado = false)
    )

    private fun capturar(nombre: String, oscuro: Boolean = false, contenido: @Composable () -> Unit) {
        regla.setContent { ObraStockTheme(darkTheme = oscuro, dynamicColor = false) { contenido() } }
        regla.waitForIdle()
        val bitmap = regla.onRoot().captureToImage().asAndroidBitmap()
        val carpeta = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "capturas").apply { mkdirs() }
        File(carpeta, "$nombre.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun login() = capturar("01_login") {
        LoginContent(false, "", "dilan.mena@obrastock.dev", "", "", ErroresLogin(), UiState.Idle, {}, {}, {}, {}, {}, {})
    }

    @Test fun loginError() = capturar("01b_login_error") {
        LoginContent(false, "", "dilan.mena@obrastock.dev", "clave", "", ErroresLogin(), UiState.Error("Correo o contraseña incorrectos."), {}, {}, {}, {}, {}, {})
    }

    @Test fun crearCuenta() = capturar("01c_crear_cuenta") {
        LoginContent(true, "Dilan Mena", "dilan.mena@obrastock.dev", "", "", ErroresLogin(), UiState.Idle, {}, {}, {}, {}, {}, {})
    }

    @Test fun loginOscuro() = capturar("01d_login_oscuro", oscuro = true) {
        LoginContent(false, "", "", "", "", ErroresLogin(), UiState.Idle, {}, {}, {}, {}, {}, {})
    }

    @Test fun bodega() = capturar("02_bodega") { contenidoBodega() }

    @Test fun bodegaOscuro() = capturar("02b_bodega_oscuro", oscuro = true) { contenidoBodega() }

    @Composable
    private fun contenidoBodega() = BodegaContent(
        state = BodegaUiState(
            obras = listOf(obra), obraActiva = obra,
            categorias = materiales.map { it.material.categoria }.distinct(),
            materiales = UiState.Success(materiales), totalEnBodega = materiales.size
        ),
        consulta = "", esAdministrador = true, pendientes = 1, sinConexion = null, sincronizando = false,
        snackbarHostState = SnackbarHostState(),
        onConsultaChange = {}, onCategoriaChange = {}, onObraChange = {}, onSincronizar = {}, onEscanear = {},
        onMaterialClick = {}, onRegistrar = {}, onAjustes = {}, onAdministrar = {}
    )

    @Test fun registro() = capturar("03_registro") {
        RegistroContent(
            state = RegistroUiState(
                obra = obra, usuario = bodeguero, materiales = materiales,
                proveedoresRecientes = listOf("Ferretería El Constructor", "Disensa Norte", "Kywi"),
                formulario = FormularioRegistro(materialId = 1, tipo = TipoMovimiento.COMPRA)
            ),
            cantidad = "40", costoTotal = "486,50", proveedor = "",
            modoCamara = ModoCamara.APAGADA, deteccion = null, snackbarHostState = SnackbarHostState(),
            onAbrirCamara = {}, onCerrarCamara = {}, onLineas = {}, onCodigo = {}, onUsarFactura = {},
            onMaterialChange = {}, onTipoChange = {}, onCantidadChange = {}, onCostoChange = {},
            onProveedorChange = {}, onFechaChange = {}, onGuardar = {}, mostrarCamaraReal = false
        )
    }

    @Test fun registroCamara() = capturar("03b_registro_camara") {
        RegistroContent(
            state = RegistroUiState(obra = obra, usuario = bodeguero, materiales = materiales),
            cantidad = "", costoTotal = "", proveedor = "",
            modoCamara = ModoCamara.FACTURA,
            deteccion = DatosFactura("FERRETERIA EL CONSTRUCTOR", ahora, 48_650, "…"),
            snackbarHostState = SnackbarHostState(),
            onAbrirCamara = {}, onCerrarCamara = {}, onLineas = {}, onCodigo = {}, onUsarFactura = {},
            onMaterialChange = {}, onTipoChange = {}, onCantidadChange = {}, onCostoChange = {},
            onProveedorChange = {}, onFechaChange = {}, onGuardar = {}, mostrarCamaraReal = false
        )
    }

    @Test fun resumen() = capturar("04_resumen") {
        ResumenContent(
            state = ResumenUiState(
                obra = obra, meses = listOf(YearMonth.now(), YearMonth.now().minusMonths(1)), periodo = null,
                resumen = UiState.Success(
                    ResumenGastos(
                        compradoCentavos = 152_300, usadoCentavos = 61_200,
                        porMaterial = listOf(
                            GastoPorMaterial(1, "Cemento Holcim 50 kg", 48_650, 21_250, stockBajo = true),
                            GastoPorMaterial(3, "Varilla corrugada 12 mm", 58_800, 19_600),
                            GastoPorMaterial(2, "Arena fina", 25_200, 12_600),
                            GastoPorMaterial(5, "Pintura látex blanca", 19_650, 7_750, stockBajo = true)
                        )
                    )
                )
            ),
            exportando = false, snackbarHostState = SnackbarHostState(),
            onPeriodoChange = {}, onHistorial = {}, onExportar = {}
        )
    }

    @Test fun detalle() = capturar("05_detalle") {
        DetalleMaterialContent(
            material = UiState.Success(materiales[0]), movimientos = movimientos,
            precio = UiState.Success(PrecioReferencia(1, "Cemento Holcim 50 kg", 850, "2026-11-30T10:00:00Z")),
            rol = Rol.ADMINISTRADOR, puedeEliminar = true, sincronizando = false,
            snackbarHostState = SnackbarHostState(),
            onVolver = {}, onConsultarPrecio = {}, onSincronizar = {}, onEliminar = {}, onRegistrar = { _, _ -> }
        )
    }

    @Test fun historial() = capturar("06_historial") {
        HistorialContent(
            state = HistorialUiState(
                obra = obra.nombre,
                dias = UiState.Success(
                    listOf(
                        "Hoy" to listOf(MovimientoConMaterial(movimientos[1], "Cemento Holcim 50 kg", "sacos")),
                        "Ayer" to listOf(MovimientoConMaterial(movimientos[0], "Cemento Holcim 50 kg", "sacos"))
                    )
                )
            ),
            onVolver = {}
        )
    }

    @Test fun ajustes() = capturar("07_ajustes") {
        AjustesContent(bodeguero, false, 1, false, SnackbarHostState(), {}, {}, {}, {}, {})
    }

    @Test fun administracion() = capturar("08_admin") {
        AdminContent(
            pestana = PestanaAdmin.CATALOGO,
            obras = UiState.Success(listOf(obra)),
            usuarios = UiState.Success(listOf(bodeguero)),
            catalogo = UiState.Success(materiales.map { it.material }),
            operando = false, miId = "u-1", snackbarHostState = SnackbarHostState(),
            onVolver = {}, onConfigurarObra = {}, onPestanaChange = {}, onCambiarRol = { _, _ -> },
            onGuardarObra = { _, _, _ -> }, onEliminarObra = {}, onGuardarMaterial = { _, _ -> }
        )
    }
}
