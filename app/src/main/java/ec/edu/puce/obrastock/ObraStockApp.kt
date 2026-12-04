package ec.edu.puce.obrastock

import android.app.Application
import ec.edu.puce.obrastock.di.AppContainer

class ObraStockApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
