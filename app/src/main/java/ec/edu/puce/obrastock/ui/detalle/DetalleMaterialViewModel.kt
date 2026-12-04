package ec.edu.puce.obrastock.ui.detalle

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Permisos
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.repository.AuthRepository
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.SincronizacionRepository
import ec.edu.puce.obrastock.ui.common.UiState
import ec.edu.puce.obrastock.ui.navigation.DetalleMaterialRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Detalle de un material + sincronización remota.
 * Los datos locales salen de Room (Flow); las acciones de red (GET precio, POST respaldo,
 * DELETE movimiento) exponen su propio estado tipado Idle → Loading → Success | Error.
 */
class DetalleMaterialViewModel(
    savedStateHandle: SavedStateHandle,
    inventarioRepository: InventarioRepository,
    authRepository: AuthRepository,
    private val sincronizacionRepository: SincronizacionRepository
) : ViewModel() {

    /**
     * Argumentos de DetalleMaterialRoute. Se leen por nombre del SavedStateHandle para que el
     * mismo ViewModel sirva en la navegación tipada (teléfono) y en el panel derecho de la
     * vista de dos columnas (tablet), donde llegan como argumentos por defecto.
     */
    private val ruta = DetalleMaterialRoute(
        obraId = checkNotNull(savedStateHandle.get<Long>(ARG_OBRA)),
        materialId = checkNotNull(savedStateHandle.get<Long>(ARG_MATERIAL))
    )

    val material: StateFlow<UiState<MaterialEnBodega>> =
        inventarioRepository.observarMaterialEnBodega(ruta.obraId, ruta.materialId)
            .map<MaterialEnBodega?, UiState<MaterialEnBodega>> { item ->
                if (item != null) UiState.Success(item) else UiState.Error("El material ya no está en esta obra")
            }
            .catch { emit(UiState.Error(it.message ?: "Error al leer la base de datos")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    val movimientos: StateFlow<List<Movimiento>> =
        inventarioRepository.observarMovimientosDeMaterial(ruta.obraId, ruta.materialId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val puedeEliminar: StateFlow<Boolean> = authRepository.usuario
        .map { u -> u != null && Permisos.puedeEliminarMovimiento(u.rol) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val rol: StateFlow<Rol?> = authRepository.usuario.map { it?.rol }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _precioRemoto = MutableStateFlow<UiState<PrecioReferencia>>(UiState.Idle)
    val precioRemoto: StateFlow<UiState<PrecioReferencia>> = _precioRemoto.asStateFlow()

    private val _sincronizacion = MutableStateFlow<UiState<String>>(UiState.Idle)
    val sincronizacion: StateFlow<UiState<String>> = _sincronizacion.asStateFlow()

    /** GET /materiales?id=eq.{id} → actualiza el precio de referencia en Room. */
    fun consultarPrecio() {
        viewModelScope.launch {
            _precioRemoto.value = UiState.Loading
            _precioRemoto.value = sincronizacionRepository.obtenerPrecioReferencia(ruta.materialId).fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Error de red") }
            )
        }
    }

    /** POST de pendientes + GET de lo nuevo. */
    fun sincronizar() {
        viewModelScope.launch {
            _sincronizacion.value = UiState.Loading
            _sincronizacion.value = sincronizacionRepository.sincronizar().fold(
                onSuccess = { r -> UiState.Success(if (r.enviados == 0) "Todo al día" else "Se enviaron ${r.enviados} movimientos") },
                onFailure = { UiState.Error(it.message ?: "Error de red") }
            )
        }
    }

    /** DELETE /movimientos?id=eq.{uuid} y luego en Room (solo administrador). */
    fun eliminarMovimiento(movimiento: Movimiento) {
        viewModelScope.launch {
            _sincronizacion.value = UiState.Loading
            _sincronizacion.value = sincronizacionRepository.eliminarMovimiento(movimiento).fold(
                onSuccess = { UiState.Success("Movimiento eliminado") },
                onFailure = { UiState.Error(it.message ?: "No se pudo eliminar") }
            )
        }
    }

    fun onMensajeMostrado() {
        _sincronizacion.value = UiState.Idle
    }

    companion object {
        // Mismos nombres que las propiedades de DetalleMaterialRoute
        const val ARG_OBRA = "obraId"
        const val ARG_MATERIAL = "materialId"
    }
}
