package ec.edu.puce.obrastock.ui.resumen

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.ResumenGastos
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.ObraRepository
import ec.edu.puce.obrastock.domain.usecase.CalcularResumenUseCase
import ec.edu.puce.obrastock.domain.usecase.GenerarCsvUseCase
import ec.edu.puce.obrastock.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class ResumenUiState(
    val obra: Obra? = null,
    val meses: List<YearMonth> = emptyList(),
    val periodo: YearMonth? = null,          // null = todo el período
    val resumen: UiState<ResumenGastos> = UiState.Loading
)

/** CSV listo para compartir. */
data class ExportacionCsv(val nombreArchivo: String, val contenido: String)

@OptIn(ExperimentalCoroutinesApi::class)
class ResumenViewModel(
    private val savedStateHandle: SavedStateHandle,
    obraRepository: ObraRepository,
    inventarioRepository: InventarioRepository,
    private val calcularResumen: CalcularResumenUseCase,
    private val generarCsv: GenerarCsvUseCase
) : ViewModel() {

    private val zona = ZoneId.systemDefault()

    /** "TODO", "2026-10" o null (todavía no elegido: se usa el mes más reciente). */
    private val periodoGuardado = savedStateHandle.getStateFlow<String?>(KEY_PERIODO, null)

    private val obra = obraRepository.observarObraActiva()

    private val datos = obra.flatMapLatest { o ->
        if (o == null) flowOf<Triple<Obra?, List<MaterialEnBodega>, List<Movimiento>>>(Triple(null, emptyList(), emptyList()))
        else combine(
            inventarioRepository.observarBodega(o.id),
            inventarioRepository.observarMovimientosDeObra(o.id)
        ) { bodega, movimientos -> Triple(o, bodega, movimientos) }
    }

    val uiState: StateFlow<ResumenUiState> = combine(datos, periodoGuardado) { (o, bodega, movimientos), guardado ->
        val meses = movimientos.map { mesDe(it.fecha) }.distinct().sortedDescending()
        val periodo = when (guardado) {
            TODO -> null
            null -> meses.firstOrNull()
            else -> runCatching { YearMonth.parse(guardado) }.getOrNull()
        }
        ResumenUiState(
            obra = o,
            meses = meses,
            periodo = periodo,
            resumen = UiState.Success(calcularResumen(bodega, movimientos, periodo?.let { rango(it) }))
        )
    }
        .flowOn(Dispatchers.Default) // agregaciones sobre listas: fuera del hilo principal
        .catch { e -> emit(ResumenUiState(resumen = UiState.Error(e.message ?: "No se pudo calcular el resumen"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ResumenUiState())

    fun onPeriodoChange(periodo: YearMonth?) {
        savedStateHandle[KEY_PERIODO] = periodo?.toString() ?: TODO
    }

    /** Arma el CSV del período elegido (en Dispatchers.Default). */
    suspend fun exportar(): ExportacionCsv? = withContext(Dispatchers.Default) {
        val (o, bodega, movimientos) = datos.first()
        o ?: return@withContext null
        val periodo = uiState.value.periodo
        val filtrados: List<Movimiento> = periodo?.let { p -> movimientos.filter { it.fecha in rango(p) } } ?: movimientos
        val sufijo = periodo?.toString() ?: "completo"
        val nombre = "obrastock_${o.nombre.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$sufijo.csv"
        ExportacionCsv(nombre, generarCsv(bodega, filtrados))
    }

    private fun mesDe(millis: Long): YearMonth = YearMonth.from(Instant.ofEpochMilli(millis).atZone(zona))

    private fun rango(mes: YearMonth): LongRange {
        val inicio = mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val fin = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli() - 1
        return inicio..fin
    }

    private companion object {
        const val KEY_PERIODO = "resumen_periodo"
        const val TODO = "TODO"
    }
}
