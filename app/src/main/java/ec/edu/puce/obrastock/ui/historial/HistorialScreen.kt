package ec.edu.puce.obrastock.ui.historial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.ObraRepository
import ec.edu.puce.obrastock.ui.common.AppViewModelFactory
import ec.edu.puce.obrastock.ui.common.CargandoPantalla
import ec.edu.puce.obrastock.ui.common.Encabezado
import ec.edu.puce.obrastock.ui.common.EstadoVacio
import ec.edu.puce.obrastock.ui.common.TituloSeccion
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.common.formatearFecha
import ec.edu.puce.obrastock.ui.detalle.FilaMovimiento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** Movimiento con el nombre y la unidad de su material, listo para mostrar. */
data class MovimientoConMaterial(val movimiento: Movimiento, val material: String, val unidad: String)

data class HistorialUiState(
    val obra: String = "",
    val dias: UiState<List<Pair<String, List<MovimientoConMaterial>>>> = UiState.Loading
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistorialViewModel(
    obraRepository: ObraRepository,
    inventarioRepository: InventarioRepository
) : ViewModel() {

    val uiState: StateFlow<HistorialUiState> = obraRepository.observarObraActiva()
        .flatMapLatest { obra ->
            if (obra == null) flowOf(HistorialUiState(dias = UiState.Success(emptyList())))
            else combine(
                inventarioRepository.observarBodega(obra.id),
                inventarioRepository.observarMovimientosDeObra(obra.id)
            ) { bodega, movimientos ->
                val nombres = bodega.associate { it.material.id to it.material }
                val dias = movimientos.map { m ->
                    val mat = nombres[m.materialId]
                    MovimientoConMaterial(m, mat?.nombre ?: "Material ${m.materialId}", mat?.unidad ?: "")
                }.groupBy { formatearFecha(it.movimiento.fecha) }.toList()
                HistorialUiState(obra = obra.nombre, dias = UiState.Success(dias))
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistorialUiState())
}

@Composable
fun HistorialScreen(
    onVolver: () -> Unit,
    viewModel: HistorialViewModel = viewModel(factory = AppViewModelFactory.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistorialContent(state = state, onVolver = onVolver)
}

/** Vista Stateless: lista agrupada por día con LazyColumn (llaves estables por uuid). */
@Composable
fun HistorialContent(state: HistorialUiState, onVolver: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Encabezado(
                titulo = "Historial",
                subtitulo = state.obra,
                navegacion = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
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
            when (val d = state.dias) {
                UiState.Idle, UiState.Loading -> CargandoPantalla()
                is UiState.Error -> EstadoVacio(Icons.Outlined.History, "No se pudo cargar", d.mensaje)
                is UiState.Success -> if (d.datos.isEmpty()) {
                    EstadoVacio(Icons.Outlined.History, "Sin movimientos", "Las compras y consumos registrados aparecerán aquí.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        d.datos.forEach { (dia, lista) ->
                            item(key = "dia_$dia") {
                                TituloSeccion(dia, Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp))
                            }
                            items(lista, key = { it.movimiento.uuid }) { m ->
                                FilaMovimiento(m.movimiento, m.unidad, titulo = m.material)
                            }
                        }
                    }
                }
            }
        }
    }
}
