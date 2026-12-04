package ec.edu.puce.obrastock.ui.common

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ec.edu.puce.obrastock.ObraStockApp
import ec.edu.puce.obrastock.di.AppContainer
import ec.edu.puce.obrastock.domain.usecase.GenerarCsvUseCase
import ec.edu.puce.obrastock.ui.AppViewModel
import ec.edu.puce.obrastock.ui.admin.AdminViewModel
import ec.edu.puce.obrastock.ui.admin.ObraAdminViewModel
import ec.edu.puce.obrastock.ui.ajustes.AjustesViewModel
import ec.edu.puce.obrastock.ui.auth.LoginViewModel
import ec.edu.puce.obrastock.ui.bodega.BodegaViewModel
import ec.edu.puce.obrastock.ui.detalle.DetalleMaterialViewModel
import ec.edu.puce.obrastock.ui.historial.HistorialViewModel
import ec.edu.puce.obrastock.ui.registro.RegistroViewModel
import ec.edu.puce.obrastock.ui.resumen.ResumenViewModel

private val CreationExtras.c: AppContainer get() = (this[APPLICATION_KEY] as ObraStockApp).container

/**
 * Fábrica única de ViewModels. createSavedStateHandle() entrega el SavedStateHandle
 * de la entrada de navegación (incluye los argumentos de la ruta tipada).
 */
object AppViewModelFactory {
    val Factory = viewModelFactory {
        initializer { AppViewModel(c.authRepository, c.preferenciasRepository, c.sincronizacionRepository) }
        initializer { LoginViewModel(createSavedStateHandle(), c.authRepository) }
        initializer {
            BodegaViewModel(
                createSavedStateHandle(), c.obraRepository, c.inventarioRepository,
                c.authRepository, c.sincronizacionRepository, c.filtrarMateriales
            )
        }
        initializer {
            RegistroViewModel(
                createSavedStateHandle(), c.obraRepository, c.inventarioRepository, c.authRepository,
                c.sincronizacionRepository, c.adminRepository, c.registrarMovimiento, c.extraerDatosFactura
            )
        }
        initializer {
            ResumenViewModel(createSavedStateHandle(), c.obraRepository, c.inventarioRepository, c.calcularResumen, GenerarCsvUseCase())
        }
        initializer { HistorialViewModel(c.obraRepository, c.inventarioRepository) }
        initializer {
            DetalleMaterialViewModel(createSavedStateHandle(), c.inventarioRepository, c.authRepository, c.sincronizacionRepository)
        }
        initializer {
            AjustesViewModel(c.authRepository, c.preferenciasRepository, c.sincronizacionRepository, c.inventarioRepository)
        }
        initializer { AdminViewModel(createSavedStateHandle(), c.adminRepository, c.authRepository) }
        initializer { ObraAdminViewModel(createSavedStateHandle(), c.adminRepository) }
    }
}
