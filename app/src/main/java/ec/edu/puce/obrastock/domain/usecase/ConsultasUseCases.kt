package ec.edu.puce.obrastock.domain.usecase

import ec.edu.puce.obrastock.domain.model.GastoPorMaterial
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.ResumenGastos
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import kotlin.math.roundToLong

/** Filtra la bodega por texto y categoría. Se ejecuta en Dispatchers.Default desde el ViewModel. */
class FiltrarMaterialesUseCase {
    operator fun invoke(
        materiales: List<MaterialEnBodega>,
        consulta: String,
        categoria: String?
    ): List<MaterialEnBodega> {
        val texto = consulta.trim()
        return materiales.filter { item ->
            (categoria == null || item.material.categoria == categoria) &&
                (texto.isEmpty() || item.material.nombre.contains(texto, ignoreCase = true))
        }.sortedWith(compareByDescending<MaterialEnBodega> { it.stockBajo }.thenBy { it.material.nombre })
    }
}

/**
 * Calcula comprado, usado y saldo por obra, opcionalmente dentro de un período.
 * "Usado" se valora al costo promedio de compra de cada material (con todas sus compras).
 */
class CalcularResumenUseCase {
    operator fun invoke(
        bodega: List<MaterialEnBodega>,
        movimientos: List<Movimiento>,
        periodo: LongRange? = null
    ): ResumenGastos {
        val porMaterial = movimientos.groupBy { it.materialId }.mapNotNull { (materialId, lista) ->
            val compras = lista.filter { it.tipo == TipoMovimiento.COMPRA }
            val cantidadComprada = compras.sumOf { it.cantidad }
            val costoPromedio =
                if (cantidadComprada > 0) compras.sumOf { it.costoTotalCentavos ?: 0L } / cantidadComprada else 0.0

            val enPeriodo = lista.filter { periodo == null || it.fecha in periodo }
            if (enPeriodo.isEmpty()) return@mapNotNull null
            val comprado = enPeriodo.filter { it.tipo == TipoMovimiento.COMPRA }.sumOf { it.costoTotalCentavos ?: 0L }
            val cantidadUsada = enPeriodo.filter { it.tipo == TipoMovimiento.CONSUMO }.sumOf { it.cantidad }
            val item = bodega.firstOrNull { it.material.id == materialId }
            GastoPorMaterial(
                materialId = materialId,
                nombre = item?.material?.nombre ?: "Material $materialId",
                compradoCentavos = comprado,
                usadoCentavos = (cantidadUsada * costoPromedio).roundToLong(),
                stockBajo = item?.stockBajo == true
            )
        }.sortedByDescending { it.compradoCentavos }

        return ResumenGastos(
            compradoCentavos = porMaterial.sumOf { it.compradoCentavos },
            usadoCentavos = porMaterial.sumOf { it.usadoCentavos },
            porMaterial = porMaterial
        )
    }
}
