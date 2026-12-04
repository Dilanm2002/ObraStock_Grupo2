package ec.edu.puce.obrastock.ui.detalle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Permisos
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.ui.common.AppViewModelFactory
import ec.edu.puce.obrastock.ui.common.AvatarInicial
import ec.edu.puce.obrastock.ui.common.BotonContorno
import ec.edu.puce.obrastock.ui.common.BotonPrincipal
import ec.edu.puce.obrastock.ui.common.CargandoPantalla
import ec.edu.puce.obrastock.ui.common.Encabezado
import ec.edu.puce.obrastock.ui.common.EstadoVacio
import ec.edu.puce.obrastock.ui.common.TarjetaContorno
import ec.edu.puce.obrastock.ui.common.TituloSeccion
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.common.formatearFechaHoraIso
import ec.edu.puce.obrastock.ui.common.cifras
import ec.edu.puce.obrastock.ui.common.formatearCantidad
import ec.edu.puce.obrastock.ui.common.formatearDinero
import ec.edu.puce.obrastock.ui.common.formatearFecha
import ec.edu.puce.obrastock.ui.theme.ObraStockTheme

@Composable
fun DetalleMaterialScreen(
    onVolver: () -> Unit,
    onRegistrarMovimiento: (materialId: Long, tipo: String) -> Unit,
    viewModel: DetalleMaterialViewModel = viewModel(factory = AppViewModelFactory.Factory)
) {
    val material by viewModel.material.collectAsStateWithLifecycle()
    val movimientos by viewModel.movimientos.collectAsStateWithLifecycle()
    val precio by viewModel.precioRemoto.collectAsStateWithLifecycle()
    val sincronizacion by viewModel.sincronizacion.collectAsStateWithLifecycle()
    val puedeEliminar by viewModel.puedeEliminar.collectAsStateWithLifecycle()
    val rol by viewModel.rol.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(sincronizacion) {
        val mensaje = when (val s = sincronizacion) {
            is UiState.Success -> s.datos
            is UiState.Error -> s.mensaje
            else -> null
        }
        if (mensaje != null) {
            viewModel.onMensajeMostrado()
            snackbar.showSnackbar(mensaje)
        }
    }

    DetalleMaterialContent(
        material = material,
        movimientos = movimientos,
        precio = precio,
        rol = rol,
        puedeEliminar = puedeEliminar,
        sincronizando = sincronizacion is UiState.Loading,
        snackbarHostState = snackbar,
        onVolver = onVolver,
        onConsultarPrecio = viewModel::consultarPrecio,
        onSincronizar = viewModel::sincronizar,
        onEliminar = viewModel::eliminarMovimiento,
        onRegistrar = { id, tipo -> onRegistrarMovimiento(id, tipo.name) }
    )
}

@Composable
fun DetalleMaterialContent(
    material: UiState<MaterialEnBodega>,
    movimientos: List<Movimiento>,
    precio: UiState<PrecioReferencia>,
    rol: Rol?,
    puedeEliminar: Boolean,
    sincronizando: Boolean,
    snackbarHostState: SnackbarHostState,
    onVolver: () -> Unit,
    onConsultarPrecio: () -> Unit,
    onSincronizar: () -> Unit,
    onEliminar: (Movimiento) -> Unit,
    onRegistrar: (Long, TipoMovimiento) -> Unit,
    modifier: Modifier = Modifier
) {
    // Id del movimiento pendiente de confirmar; rememberSaveable lo conserva al rotar.
    var porEliminarId by rememberSaveable { mutableStateOf<Long?>(null) }
    val item = (material as? UiState.Success)?.datos

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Encabezado(
                titulo = item?.material?.nombre ?: "Material",
                subtitulo = item?.material?.categoria ?: "",
                navegacion = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                acciones = {
                    IconButton(onClick = onSincronizar, enabled = !sincronizando) {
                        if (sincronizando) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.CloudSync, contentDescription = "Sincronizar")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (material) {
                UiState.Idle, UiState.Loading -> CargandoPantalla()
                is UiState.Error -> EstadoVacio(Icons.Outlined.Inventory2, "No disponible", material.mensaje)
                is UiState.Success -> LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "existencias") { TarjetaExistencias(material.datos, rol, onRegistrar) }
                    item(key = "precio") { TarjetaPrecioRemoto(material.datos, precio, onConsultarPrecio) }
                    item(key = "historial") { TituloSeccion("Historial", Modifier.padding(top = 6.dp)) }
                    if (movimientos.isEmpty()) {
                        item(key = "vacio") {
                            Text("Sin movimientos registrados", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(movimientos, key = { it.uuid }) { mov ->
                        Column {
                            FilaMovimiento(
                                movimiento = mov,
                                unidad = material.datos.material.unidad,
                                onEliminar = if (puedeEliminar) ({ porEliminarId = mov.id }) else null
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

    val aEliminar = movimientos.firstOrNull { it.id == porEliminarId }
    if (aEliminar != null) {
        AlertDialog(
            onDismissRequest = { porEliminarId = null },
            title = { Text("¿Eliminar movimiento?") },
            text = { Text("Se elimina en el servidor y en todos los teléfonos. Las existencias se recalculan.") },
            confirmButton = {
                TextButton(onClick = {
                    onEliminar(aEliminar)
                    porEliminarId = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { porEliminarId = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun TarjetaExistencias(item: MaterialEnBodega, rol: Rol?, onRegistrar: (Long, TipoMovimiento) -> Unit) {
    val c = MaterialTheme.colorScheme
    TarjetaContorno(Modifier.fillMaxWidth(), alerta = item.stockBajo) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarInicial(item.material.nombre, alerta = item.stockBajo, tamano = 56.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("En bodega", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    Text(
                        "${formatearCantidad(item.existencias)} ${item.material.unidad}",
                        style = MaterialTheme.typography.headlineMedium.cifras,
                        color = if (item.stockBajo) c.onTertiaryContainer else c.onSurface
                    )
                    Text(
                        if (item.stockBajo) "Stock bajo · mínimo ${formatearCantidad(item.minimo)} ${item.material.unidad}"
                        else "Mínimo ${formatearCantidad(item.minimo)} ${item.material.unidad}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (item.stockBajo) FontWeight.Bold else null,
                        color = if (item.stockBajo) c.onTertiaryContainer else c.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (rol == null || Permisos.puedeRegistrar(rol, TipoMovimiento.COMPRA)) {
                    BotonPrincipal("Compra", { onRegistrar(item.material.id, TipoMovimiento.COMPRA) }, Modifier.weight(1f), icono = Icons.Outlined.Add)
                }
                BotonContorno("Consumo", { onRegistrar(item.material.id, TipoMovimiento.CONSUMO) }, Modifier.weight(1f), icono = Icons.Outlined.Remove)
            }
        }
    }
}

@Composable
private fun TarjetaPrecioRemoto(item: MaterialEnBodega, precio: UiState<PrecioReferencia>, onConsultar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    TarjetaContorno(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TituloSeccion("Precio de referencia")
                when (precio) {
                    UiState.Idle -> Text(
                        item.material.precioReferenciaCentavos?.let { formatearDinero(it) + " / ${item.material.unidad}" }
                            ?: "Sin precio registrado",
                        style = MaterialTheme.typography.titleMedium.cifras
                    )
                    UiState.Loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    is UiState.Success -> {
                        Text(
                            precio.datos.precioCentavos?.let { formatearDinero(it) + " / ${item.material.unidad}" } ?: "Sin precio",
                            style = MaterialTheme.typography.titleMedium.cifras
                        )
                        Text("Actualizado en el servidor: ${formatearFechaHoraIso(precio.datos.actualizado)}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                    is UiState.Error -> Text(precio.mensaje, style = MaterialTheme.typography.bodySmall, color = c.error)
                }
            }
            TextButton(onClick = onConsultar, enabled = precio !is UiState.Loading) {
                Text(if (precio is UiState.Error) "Reintentar" else "Actualizar")
            }
        }
    }
}

/** Fila de historial: entrada (compra) o salida (consumo), con estado de respaldo. */
@Composable
fun FilaMovimiento(
    movimiento: Movimiento,
    unidad: String,
    titulo: String? = null,
    onEliminar: (() -> Unit)? = null
) {
    val c = MaterialTheme.colorScheme
    val esCompra = movimiento.tipo == TipoMovimiento.COMPRA
    Row(Modifier.padding(vertical = 12.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(40.dp)
                .background(if (esCompra) c.primaryContainer else c.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (esCompra) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast,
                contentDescription = if (esCompra) "Compra" else "Consumo",
                tint = if (esCompra) c.primary else c.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                titulo ?: if (esCompra) "Compra" else "Consumo",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                buildString {
                    if (titulo != null) append(if (esCompra) "Compra" else "Consumo").append(" · ")
                    append(formatearFecha(movimiento.fecha))
                    movimiento.proveedor?.let { append(" · ").append(it) }
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
                maxLines = 1
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (esCompra) "+" else "−") + "${formatearCantidad(movimiento.cantidad)} $unidad",
                style = MaterialTheme.typography.titleSmall.cifras,
                color = if (esCompra) c.primary else c.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                movimiento.costoTotalCentavos?.let {
                    Text(formatearDinero(it), style = MaterialTheme.typography.bodySmall.cifras, color = c.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                }
                Icon(
                    if (movimiento.sincronizado) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                    contentDescription = if (movimiento.sincronizado) "Respaldado" else "Pendiente de enviar",
                    tint = if (movimiento.sincronizado) c.primary else c.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (onEliminar != null) {
            IconButton(onClick = onEliminar) {
                Icon(Icons.Outlined.Delete, contentDescription = "Eliminar movimiento", tint = c.onSurfaceVariant)
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun DetallePreview() {
    ObraStockTheme(dynamicColor = false) {
        DetalleMaterialContent(
            material = UiState.Success(MaterialEnBodega(Material(2, "Varilla 12 mm", "Hierro", "u", 1150), 1, 3.0, 10.0)),
            movimientos = listOf(
                Movimiento(1, "a", 1, 2, TipoMovimiento.COMPRA, 80.0, 92_000, "Aceros del Pichincha", 1_791_100_000_000, sincronizado = true),
                Movimiento(2, "b", 1, 2, TipoMovimiento.CONSUMO, 77.0, null, null, 1_791_900_000_000)
            ),
            precio = UiState.Idle,
            rol = Rol.ADMINISTRADOR,
            puedeEliminar = true,
            sincronizando = false,
            snackbarHostState = remember { SnackbarHostState() },
            onVolver = {}, onConsultarPrecio = {}, onSincronizar = {}, onEliminar = {}, onRegistrar = { _, _ -> }
        )
    }
}
