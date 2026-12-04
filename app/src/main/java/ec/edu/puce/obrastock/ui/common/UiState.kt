package ec.edu.puce.obrastock.ui.common

/**
 * Estado tipado de una operación asíncrona (Room o red).
 * Al ser sellada, cada `when` en la UI es exhaustivo: si se agrega un estado,
 * el proyecto no compila hasta que la pantalla lo maneje.
 */
sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val datos: T) : UiState<T>
    data class Error(val mensaje: String) : UiState<Nothing>
}
