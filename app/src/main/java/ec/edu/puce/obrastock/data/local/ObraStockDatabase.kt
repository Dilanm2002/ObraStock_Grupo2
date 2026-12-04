package ec.edu.puce.obrastock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ec.edu.puce.obrastock.data.local.dao.ExistenciaDao
import ec.edu.puce.obrastock.data.local.dao.MaterialDao
import ec.edu.puce.obrastock.data.local.dao.MovimientoDao
import ec.edu.puce.obrastock.data.local.dao.ObraDao
import ec.edu.puce.obrastock.data.local.entity.ExistenciaObraEntity
import ec.edu.puce.obrastock.data.local.entity.MaterialEntity
import ec.edu.puce.obrastock.data.local.entity.MovimientoEntity
import ec.edu.puce.obrastock.data.local.entity.ObraEntity

/**
 * Base local: fuente única de verdad de la interfaz. Empieza vacía y se llena con lo que
 * registra la persona y con lo que trae la sincronización con el servidor.
 */
@Database(
    entities = [
        ObraEntity::class,
        MaterialEntity::class,
        ExistenciaObraEntity::class,
        MovimientoEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class ObraStockDatabase : RoomDatabase() {

    abstract fun obraDao(): ObraDao
    abstract fun materialDao(): MaterialDao
    abstract fun existenciaDao(): ExistenciaDao
    abstract fun movimientoDao(): MovimientoDao

    companion object {
        private const val NOMBRE_BD = "obrastock.db"

        @Volatile
        private var instancia: ObraStockDatabase? = null

        /** Singleton seguro entre hilos (double-checked locking). */
        fun obtener(context: Context): ObraStockDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    ObraStockDatabase::class.java,
                    NOMBRE_BD
                )
                    // Versiones 1-2: prototipo con datos de prueba y nombres anteriores; se descartan.
                    .fallbackToDestructiveMigrationFrom(true, 1, 2)
                    .build()
                    .also { instancia = it }
            }
    }
}
