package ec.edu.puce.obrastock.di

import android.content.Context
import ec.edu.puce.obrastock.data.local.ObraStockDatabase
import ec.edu.puce.obrastock.data.local.SesionStore
import ec.edu.puce.obrastock.data.remote.NeonClient
import ec.edu.puce.obrastock.data.repository.AdminRepositoryImpl
import ec.edu.puce.obrastock.data.repository.AuthRepositoryImpl
import ec.edu.puce.obrastock.data.repository.InventarioRepositoryImpl
import ec.edu.puce.obrastock.data.repository.ObraRepositoryImpl
import ec.edu.puce.obrastock.data.repository.PreferenciasRepositoryImpl
import ec.edu.puce.obrastock.data.repository.SincronizacionRepositoryImpl
import ec.edu.puce.obrastock.data.sync.ProgramadorSincronizacion
import ec.edu.puce.obrastock.domain.repository.AdminRepository
import ec.edu.puce.obrastock.domain.repository.AuthRepository
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import ec.edu.puce.obrastock.domain.repository.ObraRepository
import ec.edu.puce.obrastock.domain.repository.PreferenciasRepository
import ec.edu.puce.obrastock.domain.repository.SincronizacionRepository
import ec.edu.puce.obrastock.domain.usecase.CalcularResumenUseCase
import ec.edu.puce.obrastock.domain.usecase.ExtraerDatosFacturaUseCase
import ec.edu.puce.obrastock.domain.usecase.FiltrarMaterialesUseCase
import ec.edu.puce.obrastock.domain.usecase.RegistrarMovimientoUseCase

/**
 * Inyección de dependencias manual: un único lugar crea las implementaciones
 * y los ViewModels solo conocen las interfaces del dominio.
 */
class AppContainer(context: Context) {

    private val db = ObraStockDatabase.obtener(context)
    private val sesion = SesionStore(context)
    private val neon = NeonClient(sesion)
    private val programador = ProgramadorSincronizacion(context)

    val authRepository: AuthRepository by lazy {
        AuthRepositoryImpl(neon, sesion, db, programador)
    }

    val preferenciasRepository: PreferenciasRepository by lazy { PreferenciasRepositoryImpl(sesion) }

    val obraRepository: ObraRepository by lazy { ObraRepositoryImpl(db.obraDao(), sesion) }

    val inventarioRepository: InventarioRepository by lazy {
        InventarioRepositoryImpl(db.materialDao(), db.movimientoDao())
    }

    val sincronizacionRepository: SincronizacionRepository by lazy {
        SincronizacionRepositoryImpl(
            api = neon.api,
            sesion = sesion,
            obraDao = db.obraDao(),
            materialDao = db.materialDao(),
            existenciaDao = db.existenciaDao(),
            movimientoDao = db.movimientoDao(),
            programador = programador
        )
    }

    val adminRepository: AdminRepository by lazy {
        AdminRepositoryImpl(neon.api, sincronizacionRepository)
    }

    val registrarMovimiento by lazy { RegistrarMovimientoUseCase(inventarioRepository) }
    val filtrarMateriales by lazy { FiltrarMaterialesUseCase() }
    val calcularResumen by lazy { CalcularResumenUseCase() }
    val extraerDatosFactura by lazy { ExtraerDatosFacturaUseCase() }
}
