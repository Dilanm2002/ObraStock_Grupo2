package ec.edu.puce.obrastock.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ec.edu.puce.obrastock.ObraStockApp
import ec.edu.puce.obrastock.data.remote.ErrorRemoto
import java.util.concurrent.TimeUnit

/**
 * Programa la sincronización con WorkManager: se ejecuta en segundo plano apenas haya
 * conexión, aunque la persona haya cerrado la app.
 */
class ProgramadorSincronizacion(context: Context) {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun programar() {
        val peticion = OneTimeWorkRequestBuilder<SincronizacionWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.APPEND_OR_REPLACE, peticion)
    }

    fun cancelar() {
        workManager.cancelUniqueWork(NOMBRE)
    }

    private companion object {
        const val NOMBRE = "sincronizar_obrastock"
    }
}

class SincronizacionWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as ObraStockApp).container
        val resultado = container.sincronizacionRepository.sincronizar()
        val error = resultado.exceptionOrNull()
        return when {
            error == null -> Result.success()
            // Sin red o servidor caído: reintentar más tarde. Sin sesión o sin permiso: no insistir.
            error is ErrorRemoto && (error.codigoHttp == null || error.codigoHttp >= 500) &&
                error.message?.contains("sesión", ignoreCase = true) != true -> Result.retry()
            else -> Result.failure()
        }
    }
}
