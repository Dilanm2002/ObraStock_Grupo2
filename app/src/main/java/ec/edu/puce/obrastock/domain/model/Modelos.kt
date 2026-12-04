package ec.edu.puce.obrastock.domain.model

/*
 * Modelos de dominio: Kotlin puro, inmutables y sin dependencias de Android ni de Room.
 * El dinero se maneja en centavos (Long) para evitar errores de redondeo con Double.
 * Los ids de Obra y Material son los del servidor; el de Movimiento es el local de Room
 * y su `uuid` es el identificador compartido con el servidor.
 */

enum class Rol(val etiqueta: String) {
    ADMINISTRADOR("Administrador"),
    BODEGUERO("Bodeguero"),
    MAESTRO_OBRA("Maestro de obra");

    companion object {
        fun desde(valor: String?): Rol = entries.firstOrNull { it.name == valor } ?: MAESTRO_OBRA
    }
}

data class Usuario(
    val id: String,
    val nombre: String,
    val email: String,
    val rol: Rol
)

data class Obra(
    val id: Long,
    val nombre: String,
    val ubicacion: String
)

/** Material del catálogo general (compartido entre obras). */
data class Material(
    val id: Long,
    val nombre: String,
    val categoria: String,
    val unidad: String,
    val precioReferenciaCentavos: Long? = null,
    val codigoBarras: String? = null
)

/** Material dentro de la bodega de una obra, con existencias calculadas. */
data class MaterialEnBodega(
    val material: Material,
    val obraId: Long,
    val existencias: Double,
    val minimo: Double
) {
    val stockBajo: Boolean get() = existencias <= minimo
}

enum class TipoMovimiento { COMPRA, CONSUMO }

data class Movimiento(
    val id: Long = 0,
    val uuid: String = "",
    val obraId: Long,
    val materialId: Long,
    val tipo: TipoMovimiento,
    val cantidad: Double,
    val costoTotalCentavos: Long?,   // null en un consumo
    val proveedor: String?,          // null en un consumo
    val fecha: Long,                 // epoch millis
    val textoFactura: String? = null,
    val registradoPor: String = "",
    val sincronizado: Boolean = false
)

data class GastoPorMaterial(
    val materialId: Long,
    val nombre: String,
    val compradoCentavos: Long,
    val usadoCentavos: Long,
    val stockBajo: Boolean = false
)

data class ResumenGastos(
    val compradoCentavos: Long,
    val usadoCentavos: Long,
    val porMaterial: List<GastoPorMaterial>
) {
    val saldoCentavos: Long get() = compradoCentavos - usadoCentavos

    companion object {
        val VACIO = ResumenGastos(0, 0, emptyList())
    }
}

/** Precio de referencia que entrega la API REST. */
data class PrecioReferencia(
    val materialId: Long,
    val nombre: String,
    val precioCentavos: Long?,
    val actualizado: String
)

/** Persona asignada a una obra. */
data class MiembroObra(
    val obraId: Long,
    val usuario: Usuario
)

/** Datos que la IA extrae de una factura; la persona los confirma antes de guardar. */
data class DatosFactura(
    val proveedor: String? = null,
    val fecha: Long? = null,
    val totalCentavos: Long? = null,
    val textoCompleto: String = ""
) {
    val tieneDatos: Boolean get() = proveedor != null || fecha != null || totalCentavos != null
}

/** Resultado de una sincronización con el servidor. */
data class ResultadoSincronizacion(
    val enviados: Int,
    val obras: Int,
    val movimientosRecibidos: Int
)
