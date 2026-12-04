package ec.edu.puce.obrastock.domain.usecase

import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Permisos
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.repository.InventarioRepository
import java.util.UUID
import kotlin.math.roundToLong

/** Datos crudos del formulario, tal como los escribe la persona. */
data class EntradaMovimiento(
    val obraId: Long,
    val materialId: Long?,
    val tipo: TipoMovimiento,
    val cantidadTexto: String,
    val costoTotalTexto: String,
    val proveedor: String,
    val existenciasDisponibles: Double,
    val fecha: Long,
    val rol: Rol,
    val usuarioId: String,
    val textoFactura: String? = null
)

data class ErroresMovimiento(
    val tipo: String? = null,
    val material: String? = null,
    val cantidad: String? = null,
    val costo: String? = null,
    val proveedor: String? = null
) {
    val hayErrores: Boolean
        get() = tipo != null || material != null || cantidad != null || costo != null || proveedor != null
}

sealed interface ResultadoValidacion {
    data class Valido(val movimiento: Movimiento) : ResultadoValidacion
    data class Invalido(val errores: ErroresMovimiento) : ResultadoValidacion
}

/**
 * Regla de negocio del registro: valida el formulario y el permiso del rol y, si todo
 * es correcto, guarda el movimiento. La validación es una función pura (se prueba sin Android).
 */
class RegistrarMovimientoUseCase(
    private val inventario: InventarioRepository
) {

    fun validar(entrada: EntradaMovimiento): ResultadoValidacion {
        val cantidad = aNumero(entrada.cantidadTexto)
        val costo = aNumero(entrada.costoTotalTexto)
        val esCompra = entrada.tipo == TipoMovimiento.COMPRA

        val errores = ErroresMovimiento(
            tipo = if (!Permisos.puedeRegistrar(entrada.rol, entrada.tipo))
                "Tu rol (${entrada.rol.etiqueta}) no puede registrar compras" else null,
            material = if (entrada.materialId == null) "Elige un material" else null,
            cantidad = when {
                entrada.cantidadTexto.isBlank() -> "Ingresa la cantidad"
                cantidad == null -> "Solo números (ej. 12 o 2,5)"
                cantidad <= 0.0 -> "Debe ser mayor que cero"
                !esCompra && cantidad > entrada.existenciasDisponibles ->
                    "Solo hay ${formatear(entrada.existenciasDisponibles)} en bodega"
                else -> null
            },
            costo = when {
                !esCompra -> null
                entrada.costoTotalTexto.isBlank() -> "Ingresa el total de la compra"
                costo == null -> "Solo números (ej. 486,50)"
                costo <= 0.0 -> "Debe ser mayor que cero"
                else -> null
            },
            proveedor = if (esCompra && entrada.proveedor.isBlank()) "Ingresa el proveedor" else null
        )

        if (errores.hayErrores) return ResultadoValidacion.Invalido(errores)

        return ResultadoValidacion.Valido(
            Movimiento(
                uuid = UUID.randomUUID().toString(),
                obraId = entrada.obraId,
                materialId = entrada.materialId!!,
                tipo = entrada.tipo,
                cantidad = cantidad!!,
                costoTotalCentavos = if (esCompra) (costo!! * 100).roundToLong() else null,
                proveedor = if (esCompra) entrada.proveedor.trim() else null,
                fecha = entrada.fecha,
                textoFactura = if (esCompra) entrada.textoFactura else null,
                registradoPor = entrada.usuarioId
            )
        )
    }

    suspend operator fun invoke(movimiento: Movimiento): Long =
        inventario.registrarMovimiento(movimiento)

    /** Acepta coma o punto decimal: "486,50" y "486.50" valen lo mismo. */
    private fun aNumero(texto: String): Double? = texto.replace(',', '.').trim().toDoubleOrNull()

    private fun formatear(valor: Double): String =
        if (valor % 1.0 == 0.0) valor.toLong().toString() else valor.toString()
}
