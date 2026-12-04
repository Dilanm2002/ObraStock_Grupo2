package ec.edu.puce.obrastock.domain.usecase

import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Arma el CSV de movimientos (UTF-8, separado por comas) para abrirlo en Excel o Sheets. */
class GenerarCsvUseCase(private val zona: ZoneId = ZoneId.systemDefault()) {

    private val formatoFecha = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    operator fun invoke(bodega: List<MaterialEnBodega>, movimientos: List<Movimiento>): String {
        val nombres = bodega.associate { it.material.id to (it.material.nombre to it.material.unidad) }
        val filas = movimientos.sortedBy { it.fecha }.map { m ->
            val (nombre, unidad) = nombres[m.materialId] ?: ("Material ${m.materialId}" to "")
            listOf(
                formatoFecha.format(Instant.ofEpochMilli(m.fecha).atZone(zona)),
                nombre,
                if (m.tipo == TipoMovimiento.COMPRA) "Compra" else "Consumo",
                m.cantidad.toString(),
                unidad,
                m.costoTotalCentavos?.let { "%.2f".format(java.util.Locale.ROOT, it / 100.0) } ?: "",
                m.proveedor ?: ""
            ).joinToString(",") { celda(it) }
        }
        return (listOf("fecha,material,tipo,cantidad,unidad,costo_total_usd,proveedor") + filas)
            .joinToString("\r\n")
    }

    /** Escapa comillas y separadores según RFC 4180. */
    private fun celda(valor: String): String =
        if (valor.any { it == ',' || it == '"' || it == '\n' }) "\"" + valor.replace("\"", "\"\"") + "\"" else valor
}
