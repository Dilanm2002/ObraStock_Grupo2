package ec.edu.puce.obrastock.ui.resumen

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.puce.obrastock.domain.model.GastoPorMaterial
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.ResumenGastos
import ec.edu.puce.obrastock.ui.common.AppViewModelFactory
import ec.edu.puce.obrastock.ui.common.BotonContorno
import ec.edu.puce.obrastock.ui.common.BotonPrincipal
import ec.edu.puce.obrastock.ui.common.CargandoPantalla
import ec.edu.puce.obrastock.ui.common.Encabezado
import ec.edu.puce.obrastock.ui.common.EstadoVacio
import ec.edu.puce.obrastock.ui.common.TarjetaContorno
import ec.edu.puce.obrastock.ui.common.TituloSeccion
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.common.cifras
import ec.edu.puce.obrastock.ui.common.formatearDineroCorto
import ec.edu.puce.obrastock.ui.common.formatearMes
import ec.edu.puce.obrastock.ui.theme.ObraStockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth

@Composable
fun ResumenScreen(
    onHistorial: () -> Unit,
    viewModel: ResumenViewModel = viewModel(factory = AppViewModelFactory.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var exportando by remember { mutableStateOf(false) }

    ResumenContent(
        state = state,
        exportando = exportando,
        snackbarHostState = snackbar,
        onPeriodoChange = viewModel::onPeriodoChange,
        onHistorial = onHistorial,
        onExportar = {
            scope.launch {
                exportando = true
                val exportacion = viewModel.exportar()
                exportando = false
                if (exportacion == null) snackbar.showSnackbar("No hay datos para exportar")
                else compartirCsv(context, exportacion)
            }
        }
    )
}

/** Escribe el CSV en caché (Dispatchers.IO) y abre el menú de compartir de Android. */
private suspend fun compartirCsv(context: Context, exportacion: ExportacionCsv) {
    val archivo = withContext(Dispatchers.IO) {
        File(context.cacheDir, "exportes").apply { mkdirs() }
            .resolve(exportacion.nombreArchivo)
            .apply { writeText("﻿" + exportacion.contenido) } // BOM: Excel respeta tildes
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.archivos", archivo)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, exportacion.nombreArchivo)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Exportar CSV"))
}

@Composable
fun ResumenContent(
    state: ResumenUiState,
    exportando: Boolean,
    snackbarHostState: SnackbarHostState,
    onPeriodoChange: (YearMonth?) -> Unit,
    onHistorial: () -> Unit,
    onExportar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Encabezado(
                titulo = state.obra?.nombre ?: "ObraStock",
                subtitulo = "Resumen de gastos",
                acciones = { SelectorPeriodo(state.meses, state.periodo, onPeriodoChange) }
            )
        }
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val r = state.resumen) {
                UiState.Idle, UiState.Loading -> CargandoPantalla()
                is UiState.Error -> EstadoVacio(Icons.Outlined.BarChart, "No se pudo calcular", r.mensaje)
                is UiState.Success ->
                    if (r.datos.porMaterial.isEmpty()) {
                        EstadoVacio(
                            Icons.Outlined.BarChart,
                            "Sin movimientos",
                            "Cuando se registren compras y consumos, aquí verás cuánto se gastó."
                        )
                    } else {
                        DetalleResumen(r.datos, exportando, onExportar, onHistorial)
                    }
            }
        }
    }
}

/** Píldora "Octubre ▾" del diseño: cambia el mes del resumen. */
@Composable
private fun SelectorPeriodo(meses: List<YearMonth>, periodo: YearMonth?, onPeriodoChange: (YearMonth?) -> Unit) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { abierto = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    periodo?.let { formatearMes(it, conAnio = it.year != YearMonth.now().year) } ?: "Todo",
                    style = MaterialTheme.typography.labelLarge
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Elegir período")
            }
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(text = { Text("Todo el período") }, onClick = { abierto = false; onPeriodoChange(null) })
            meses.forEach { mes ->
                DropdownMenuItem(text = { Text(formatearMes(mes)) }, onClick = { abierto = false; onPeriodoChange(mes) })
            }
        }
    }
}

@Composable
private fun DetalleResumen(
    resumen: ResumenGastos,
    exportando: Boolean,
    onExportar: () -> Unit,
    onHistorial: () -> Unit
) {
    val maximo = resumen.porMaterial.maxOfOrNull { it.compradoCentavos }?.coerceAtLeast(1L) ?: 1L

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "totales") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TarjetaTotal("Comprado", resumen.compradoCentavos, Modifier.weight(1f))
                TarjetaTotal("Usado", resumen.usadoCentavos, Modifier.weight(1f))
                TarjetaTotal("Saldo", resumen.saldoCentavos, Modifier.weight(1f), resaltada = true)
            }
        }
        item(key = "titulo") { TituloSeccion("Comprado por material", Modifier.padding(top = 8.dp)) }
        items(resumen.porMaterial, key = { it.materialId }) { gasto ->
            FilaGasto(gasto, progreso = gasto.compradoCentavos.toFloat() / maximo)
        }
        item(key = "acciones") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                BotonPrincipal("Exportar CSV", onExportar, Modifier.weight(1f), cargando = exportando, icono = Icons.Outlined.FileDownload)
                BotonContorno("Historial", onHistorial, Modifier.weight(1f), icono = Icons.Outlined.History)
            }
        }
    }
}

@Composable
private fun TarjetaTotal(titulo: String, centavos: Long, modifier: Modifier = Modifier, resaltada: Boolean = false) {
    val c = MaterialTheme.colorScheme
    TarjetaContorno(modifier = modifier.heightIn(min = 104.dp), resaltada = resaltada) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(titulo, style = MaterialTheme.typography.bodyMedium, color = if (resaltada) c.primary else c.onSurfaceVariant)
            Text(
                formatearDineroCorto(centavos),
                style = MaterialTheme.typography.titleLarge.cifras,
                color = if (resaltada) c.primary else c.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/** Barra horizontal: largo proporcional a lo comprado; ámbar si el material tiene stock bajo. */
@Composable
private fun FilaGasto(gasto: GastoPorMaterial, progreso: Float) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(gasto.nombre, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                if (gasto.stockBajo) {
                    Spacer(Modifier.width(8.dp))
                    // La barra ámbar se explica con texto: el color nunca es la única señal
                    Text(
                        "Stock bajo",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onTertiaryContainer,
                        modifier = Modifier
                            .background(c.tertiaryContainer, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(c.surfaceContainerHigh)
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progreso.coerceIn(0.04f, 1f))
                        .clip(CircleShape)
                        .background(if (gasto.stockBajo) c.tertiary else c.primary)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Usado ${formatearDineroCorto(gasto.usadoCentavos)} de lo comprado",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(16.dp))
        Text(
            formatearDineroCorto(gasto.compradoCentavos),
            style = MaterialTheme.typography.titleSmall.cifras,
            modifier = Modifier.padding(bottom = 0.dp)
        )
    }
}

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun ResumenPreview() {
    ObraStockTheme(dynamicColor = false) {
        ResumenContent(
            state = ResumenUiState(
                obra = Obra(1, "Casa Quito Norte", "Quito"),
                meses = listOf(YearMonth.of(2026, 10)),
                periodo = YearMonth.of(2026, 10),
                resumen = UiState.Success(
                    ResumenGastos(
                        compradoCentavos = 425_000,
                        usadoCentavos = 312_000,
                        porMaterial = listOf(
                            GastoPorMaterial(1, "Cemento", 148_000, 90_000),
                            GastoPorMaterial(2, "Varilla", 112_000, 107_800, stockBajo = true),
                            GastoPorMaterial(3, "Arena", 61_000, 20_000),
                            GastoPorMaterial(4, "Ladrillo", 104_000, 94_200)
                        )
                    )
                )
            ),
            exportando = false,
            snackbarHostState = remember { SnackbarHostState() },
            onPeriodoChange = {},
            onHistorial = {},
            onExportar = {}
        )
    }
}
