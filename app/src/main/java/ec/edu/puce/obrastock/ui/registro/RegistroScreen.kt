package ec.edu.puce.obrastock.ui.registro

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.puce.obrastock.domain.model.DatosFactura
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.model.Usuario
import ec.edu.puce.obrastock.ui.admin.DialogoMaterial
import ec.edu.puce.obrastock.ui.common.AppViewModelFactory
import ec.edu.puce.obrastock.ui.common.BotonOscuro
import ec.edu.puce.obrastock.ui.common.BotonPrincipal
import ec.edu.puce.obrastock.ui.common.CampoFila
import ec.edu.puce.obrastock.ui.common.EstadoVacio
import ec.edu.puce.obrastock.ui.common.SelectorPildoras
import ec.edu.puce.obrastock.ui.common.TarjetaContorno
import ec.edu.puce.obrastock.ui.common.TituloSeccion
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.common.formatearCantidad
import ec.edu.puce.obrastock.ui.common.formatearDinero
import ec.edu.puce.obrastock.ui.common.formatearFecha
import ec.edu.puce.obrastock.ui.common.marco
import ec.edu.puce.obrastock.ui.theme.ObraStockTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Stateful: conecta el ViewModel, los permisos de cámara y la navegación al guardar. */
@Composable
fun RegistroScreen(
    onGuardado: () -> Unit,
    viewModel: RegistroViewModel = viewModel(factory = AppViewModelFactory.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cantidad by viewModel.cantidad.collectAsStateWithLifecycle()
    val costo by viewModel.costoTotal.collectAsStateWithLifecycle()
    val proveedor by viewModel.proveedor.collectAsStateWithLifecycle()
    val modoCamara by viewModel.modoCamara.collectAsStateWithLifecycle()
    val deteccion by viewModel.deteccionFactura.collectAsStateWithLifecycle()
    val aviso by viewModel.aviso.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Permiso de cámara en tiempo de ejecución; el modo pedido se recuerda al rotar
    var modoPendiente by rememberSaveable { mutableStateOf(ModoCamara.APAGADA) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) viewModel.abrirCamara(modoPendiente)
    }
    val abrirCamara: (ModoCamara) -> Unit = { modo ->
        val tiene = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (tiene) viewModel.abrirCamara(modo) else {
            modoPendiente = modo
            pedirPermiso.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(state.guardado) {
        when (val g = state.guardado) {
            is UiState.Success -> {
                viewModel.onGuardadoConsumido()
                onGuardado()
            }
            is UiState.Error -> snackbar.showSnackbar(g.mensaje)
            else -> Unit
        }
    }
    LaunchedEffect(aviso) {
        aviso?.let {
            viewModel.onAvisoMostrado()
            snackbar.showSnackbar(it)
        }
    }

    RegistroContent(
        state = state,
        cantidad = cantidad,
        costoTotal = costo,
        proveedor = proveedor,
        modoCamara = modoCamara,
        deteccion = deteccion,
        snackbarHostState = snackbar,
        onAbrirCamara = abrirCamara,
        onCerrarCamara = viewModel::cerrarCamara,
        onLineas = viewModel::onLineasReconocidas,
        onCodigo = viewModel::onCodigoDetectado,
        onUsarFactura = viewModel::usarDatosFactura,
        onMaterialChange = viewModel::onMaterialChange,
        onTipoChange = viewModel::onTipoChange,
        onCantidadChange = viewModel::onCantidadChange,
        onCostoChange = viewModel::onCostoChange,
        onProveedorChange = viewModel::onProveedorChange,
        onFechaChange = viewModel::onFechaChange,
        onGuardar = viewModel::guardar,
        onCrearMaterial = viewModel::crearMaterial
    )
}

/** Stateless: solo dibuja y eleva eventos (state hoisting). */
@Composable
fun RegistroContent(
    state: RegistroUiState,
    cantidad: String,
    costoTotal: String,
    proveedor: String,
    modoCamara: ModoCamara,
    deteccion: DatosFactura?,
    snackbarHostState: SnackbarHostState,
    onAbrirCamara: (ModoCamara) -> Unit,
    onCerrarCamara: () -> Unit,
    onLineas: (List<String>) -> Unit,
    onCodigo: (String) -> Unit,
    onUsarFactura: () -> Unit,
    onMaterialChange: (Long) -> Unit,
    onTipoChange: (TipoMovimiento) -> Unit,
    onCantidadChange: (String) -> Unit,
    onCostoChange: (String) -> Unit,
    onProveedorChange: (String) -> Unit,
    onFechaChange: (Long) -> Unit,
    onGuardar: () -> Unit,
    modifier: Modifier = Modifier,
    onCrearMaterial: (Material, Double) -> Unit = { _, _ -> },
    mostrarCamaraReal: Boolean = true
) {
    val esCompra = state.formulario.tipo == TipoMovimiento.COMPRA
    // El diálogo de material nuevo se recuerda al rotar
    var creandoMaterial by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        if (state.obra == null || state.materiales.isEmpty()) {
            EstadoVacio(
                icono = Icons.AutoMirrored.Outlined.ReceiptLong,
                titulo = "Nada que registrar todavía",
                mensaje = when {
                    state.obra == null -> "Primero el administrador debe crear una obra y asignarte a ella."
                    state.puedeCrearMaterial -> "Esta obra aún no tiene materiales. Agrega el primero."
                    else -> "Esta obra aún no tiene materiales. Pide al administrador o al bodeguero que los agregue."
                },
                modifier = Modifier.padding(innerPadding),
                accion = if (state.obra != null && state.puedeCrearMaterial) "Agregar material" else null,
                onAccion = { creandoMaterial = true }
            )
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            PanelCamara(
                modo = modoCamara,
                deteccion = deteccion,
                puedeLeerFactura = TipoMovimiento.COMPRA in state.tiposPermitidos,
                mostrarCamaraReal = mostrarCamaraReal,
                onAbrir = onAbrirCamara,
                onCerrar = onCerrarCamara,
                onLineas = onLineas,
                onCodigo = onCodigo,
                onUsarFactura = onUsarFactura
            )

            // Tarjeta de datos que sube sobre el panel oscuro, como en el diseño
            TarjetaContorno(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .offset(y = (-16).dp)
                    .fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.creandoMaterial) LinearProgressIndicator(Modifier.fillMaxWidth())

                    // 1. Primero la decisión que cambia el resto del formulario
                    TituloSeccion("¿Qué vas a registrar?")
                    SelectorPildoras(
                        opciones = listOf("Compra", "Consumo"),
                        seleccionada = if (esCompra) 0 else 1,
                        onSeleccion = { onTipoChange(if (it == 0) TipoMovimiento.COMPRA else TipoMovimiento.CONSUMO) },
                        habilitadas = listOf(
                            TipoMovimiento.COMPRA in state.tiposPermitidos,
                            TipoMovimiento.CONSUMO in state.tiposPermitidos
                        )
                    )
                    Text(
                        when {
                            TipoMovimiento.COMPRA !in state.tiposPermitidos ->
                                "Como ${state.usuario?.rol?.etiqueta?.lowercase()} solo registras consumos."
                            esCompra -> "Compra: entra material a la bodega con su factura."
                            else -> "Consumo: sale material de la bodega para usarlo en la obra."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.errores.tipo?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Separador()

                    // 2. Qué material y cuánto
                    TituloSeccion("Material")
                    SelectorMaterial(
                        materiales = state.materiales,
                        seleccionado = state.materialSeleccionado,
                        error = state.errores.material,
                        puedeCrear = state.puedeCrearMaterial,
                        onMaterialChange = onMaterialChange,
                        onNuevo = { creandoMaterial = true }
                    )
                    CampoFila(
                        etiqueta = "Cantidad",
                        valor = cantidad,
                        onValorChange = onCantidadChange,
                        marcador = "0",
                        sufijo = state.materialSeleccionado?.material?.unidad,
                        error = state.errores.cantidad,
                        teclado = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)
                    )
                    Text(
                        state.materialSeleccionado?.let { "En bodega: ${formatearCantidad(it.existencias)} ${it.material.unidad}" }
                            ?: if (state.puedeCrearMaterial) "¿No está en la lista? Elige «Agregar material nuevo»."
                            else "¿No está en la lista? Pide al administrador o al bodeguero que lo agregue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // 3. Solo en una compra: a quién, cuándo y cuánto se pagó
                    if (esCompra) {
                        Separador()
                        TituloSeccion(if (state.formulario.textoFactura != null) "Datos leídos de la factura" else "Datos de la factura")
                        CampoFila(
                            etiqueta = "Proveedor",
                            valor = proveedor,
                            onValorChange = onProveedorChange,
                            marcador = "Nombre del proveedor",
                            error = state.errores.proveedor,
                            teclado = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
                        )
                        SugerenciasProveedor(state.proveedoresRecientes, proveedor, onProveedorChange)
                        CampoFecha(state.formulario.fecha, onFechaChange)
                        CampoFila(
                            etiqueta = "Total pagado",
                            valor = costoTotal,
                            onValorChange = onCostoChange,
                            prefijo = "$ ",
                            marcador = "0,00",
                            error = state.errores.costo,
                            teclado = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done)
                        )
                    } else {
                        CampoFecha(state.formulario.fecha, onFechaChange)
                    }

                    Spacer(Modifier.height(8.dp))
                    BotonOscuro(
                        texto = "Confirmar y guardar",
                        onClick = onGuardar,
                        cargando = state.guardado is UiState.Loading,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (creandoMaterial) {
        DialogoMaterial(
            material = null,
            onGuardar = {},
            onCerrar = { creandoMaterial = false },
            nombreObra = state.obra?.nombre,
            onGuardarEnObra = { material, minimo ->
                onCrearMaterial(material, minimo)
                creandoMaterial = false
            }
        )
    }
}

@Composable
private fun Separador() {
    Spacer(Modifier.height(8.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(4.dp))
}

/**
 * Proveedores usados antes en la obra (reconocer en lugar de recordar, H6).
 * Un proveedor nuevo se crea simplemente escribiendo su nombre.
 */
@Composable
private fun SugerenciasProveedor(recientes: List<String>, actual: String, onElegir: (String) -> Unit) {
    val opciones = recientes.filter { !it.equals(actual.trim(), ignoreCase = true) }
    if (opciones.isEmpty()) {
        if (actual.isBlank()) {
            Text(
                "Escribe el nombre; si es nuevo, queda guardado con esta compra.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    Text("Usados antes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        opciones.forEach { p ->
            SuggestionChip(onClick = { onElegir(p) }, label = { Text(p) })
        }
    }
}

/** Panel oscuro superior: invita a escanear o muestra la cámara con el marco naranja. */
@Composable
private fun PanelCamara(
    modo: ModoCamara,
    deteccion: DatosFactura?,
    puedeLeerFactura: Boolean,
    mostrarCamaraReal: Boolean,
    onAbrir: (ModoCamara) -> Unit,
    onCerrar: () -> Unit,
    onLineas: (List<String>) -> Unit,
    onCodigo: (String) -> Unit,
    onUsarFactura: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.inverseSurface)
            .statusBarsPadding()
            .height(if (modo == ModoCamara.APAGADA) 250.dp else 360.dp)
    ) {
        if (modo == ModoCamara.APAGADA) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = c.inverseOnSurface, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    "Escanea la factura o el código del material",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inverseOnSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    "La IA lee los datos en el teléfono, sin internet",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inverseOnSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (puedeLeerFactura) {
                        BotonPrincipal("Leer factura", { onAbrir(ModoCamara.FACTURA) }, icono = Icons.AutoMirrored.Outlined.ReceiptLong)
                    }
                    OutlinedButton(
                        onClick = { onAbrir(ModoCamara.CODIGO) },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, c.inverseOnSurface.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inverseOnSurface),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Leer código", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            if (mostrarCamaraReal) {
                VistaCamara(modo = modo, onLineas = onLineas, onCodigo = onCodigo, modifier = Modifier.fillMaxSize())
            }
            val detectada = modo == ModoCamara.FACTURA && deteccion?.tieneDatos == true
            // Marco naranja del diseño
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = 40.dp, end = 40.dp, top = 20.dp, bottom = 48.dp)
                    .marco(if (detectada) c.primary else c.inverseOnSurface.copy(alpha = 0.6f))
            )
            Surface(
                onClick = onCerrar,
                shape = CircleShape,
                color = c.inverseSurface.copy(alpha = 0.6f),
                contentColor = c.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, contentDescription = "Cerrar cámara") }
            }
            // Píldora inferior: "Factura detectada" se toca para usar los datos
            Surface(
                onClick = { if (detectada) onUsarFactura() },
                enabled = detectada,
                shape = RoundedCornerShape(50),
                color = if (detectada) c.primary else c.inverseSurface.copy(alpha = 0.75f),
                contentColor = if (detectada) c.onPrimary else c.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
            ) {
                Text(
                    text = when {
                        modo == ModoCamara.CODIGO -> "Apunta al código de barras"
                        detectada -> "Factura detectada · " + listOfNotNull(
                            deteccion?.totalCentavos?.let { formatearDinero(it) }
                        ).joinToString() + "  Usar datos"
                        else -> "Apunta a la factura"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectorMaterial(
    materiales: List<MaterialEnBodega>,
    seleccionado: MaterialEnBodega?,
    error: String?,
    puedeCrear: Boolean,
    onMaterialChange: (Long) -> Unit,
    onNuevo: () -> Unit
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Box {
        CampoFila(
            etiqueta = "Material",
            valor = seleccionado?.material?.nombre ?: "",
            onValorChange = {},
            marcador = "Elegir ▾",
            error = error,
            onClick = { abierto = true }
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            materiales.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.material.nombre, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(16.dp))
                            Text(
                                "${formatearCantidad(item.existencias)} ${item.material.unidad}",
                                color = if (item.stockBajo) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onMaterialChange(item.material.id)
                        abierto = false
                    }
                )
            }
            if (puedeCrear) {
                HorizontalDivider()
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    text = { Text("Agregar material nuevo", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        abierto = false
                        onNuevo()
                    }
                )
            }
        }
    }
}

/** Fecha con selector de calendario (Material 3). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoFecha(fecha: Long, onFechaChange: (Long) -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    CampoFila(
        etiqueta = "Fecha",
        valor = formatearFecha(fecha),
        onValorChange = {},
        onClick = { abierto = true }
    )
    if (abierto) {
        val zona = ZoneId.systemDefault()
        // El DatePicker trabaja en UTC: se convierte el día local a medianoche UTC y viceversa
        val inicial = Instant.ofEpochMilli(fecha).atZone(zona).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = inicial,
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= System.currentTimeMillis()
            }
        )
        DatePickerDialog(
            onDismissRequest = { abierto = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { utc ->
                        val dia = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                        onFechaChange(dia.atTime(12, 0).atZone(zona).toInstant().toEpochMilli())
                    }
                    abierto = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = estado)
        }
    }
}

@Preview(showBackground = true, heightDp = 820)
@Composable
private fun RegistroPreview() {
    val cemento = MaterialEnBodega(Material(1, "Cemento", "Cemento", "sacos"), 1, 40.0, 20.0)
    ObraStockTheme(dynamicColor = false) {
        RegistroContent(
            state = RegistroUiState(
                obra = Obra(1, "Casa Quito Norte", "Quito"),
                usuario = Usuario("u", "Ana", "ana@obra.ec", Rol.BODEGUERO),
                materiales = listOf(cemento),
                formulario = FormularioRegistro(materialId = 1, fecha = LocalDate.of(2026, 10, 12).toEpochDay() * 86_400_000, textoFactura = "...")
            ),
            cantidad = "40",
            costoTotal = "486,50",
            proveedor = "Ferretería El Constructor",
            modoCamara = ModoCamara.FACTURA,
            deteccion = DatosFactura("FERRETERIA EL CONSTRUCTOR", null, 48_650),
            snackbarHostState = remember { SnackbarHostState() },
            onAbrirCamara = {}, onCerrarCamara = {}, onLineas = {}, onCodigo = {}, onUsarFactura = {},
            onMaterialChange = {}, onTipoChange = {}, onCantidadChange = {}, onCostoChange = {},
            onProveedorChange = {}, onFechaChange = {}, onGuardar = {},
            mostrarCamaraReal = false
        )
    }
}
