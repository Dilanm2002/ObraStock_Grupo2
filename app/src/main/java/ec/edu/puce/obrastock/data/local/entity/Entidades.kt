package ec.edu.puce.obrastock.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ec.edu.puce.obrastock.domain.model.TipoMovimiento

/*
 * Esquema local (caché offline-first). Convención de nombres: cada tabla tiene un
 * seudónimo de 3 letras que prefija sus atributos (Obras → OBR_, Materiales → MAT_,
 * Existencias → EXI_, Movimientos → MOV_). Las llaves foráneas conservan el nombre
 * del atributo que referencian (OBR_Codigo, MAT_Codigo, USU_Codigo), igual que en el servidor.
 *
 * Cada tabla tiene su llave primaria local autogenerada (*_IdLocal) y, aparte, el código
 * del servidor (*_Codigo) con índice único, que es el que se usa para relacionar y sincronizar.
 */

/** Obras (OBR) */
@Entity(
    tableName = "Obras",
    indices = [Index(value = ["OBR_Codigo"], unique = true)]
)
data class ObraEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "OBR_IdLocal") val localId: Long = 0,
    @ColumnInfo(name = "OBR_Codigo") val idRemoto: Long,
    @ColumnInfo(name = "OBR_Nombre") val nombre: String,
    @ColumnInfo(name = "OBR_Ubicacion") val ubicacion: String
)

/** Materiales (MAT): catálogo general compartido entre obras. */
@Entity(
    tableName = "Materiales",
    indices = [Index(value = ["MAT_Codigo"], unique = true), Index(value = ["MAT_CodigoBarras"])]
)
data class MaterialEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "MAT_IdLocal") val localId: Long = 0,
    @ColumnInfo(name = "MAT_Codigo") val idRemoto: Long,
    @ColumnInfo(name = "MAT_Nombre") val nombre: String,
    @ColumnInfo(name = "MAT_Categoria") val categoria: String,
    @ColumnInfo(name = "MAT_Unidad") val unidad: String,
    @ColumnInfo(name = "MAT_PrecioRefCentavos") val precioReferenciaCentavos: Long?,
    @ColumnInfo(name = "MAT_CodigoBarras") val codigoBarras: String?
)

/**
 * Existencias (EXI): qué materiales maneja cada obra y su mínimo de alerta.
 * Las existencias NO se guardan: se calculan como Σ compras − Σ consumos.
 */
@Entity(
    tableName = "Existencias",
    foreignKeys = [
        ForeignKey(
            entity = ObraEntity::class,
            parentColumns = ["OBR_Codigo"],
            childColumns = ["OBR_Codigo"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MaterialEntity::class,
            parentColumns = ["MAT_Codigo"],
            childColumns = ["MAT_Codigo"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["OBR_Codigo", "MAT_Codigo"], unique = true),
        Index(value = ["MAT_Codigo"])
    ]
)
data class ExistenciaObraEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "EXI_IdLocal") val localId: Long = 0,
    @ColumnInfo(name = "OBR_Codigo") val obraId: Long,
    @ColumnInfo(name = "MAT_Codigo") val materialId: Long,
    @ColumnInfo(name = "EXI_Minimo") val minimo: Double
)

/** Movimientos (MOV): compras y consumos. */
@Entity(
    tableName = "Movimientos",
    foreignKeys = [
        ForeignKey(
            entity = ObraEntity::class,
            parentColumns = ["OBR_Codigo"],
            childColumns = ["OBR_Codigo"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MaterialEntity::class,
            parentColumns = ["MAT_Codigo"],
            childColumns = ["MAT_Codigo"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["MOV_Codigo"], unique = true),
        Index(value = ["OBR_Codigo"]),
        Index(value = ["MAT_Codigo"])
    ]
)
data class MovimientoEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "MOV_IdLocal") val localId: Long = 0,
    @ColumnInfo(name = "MOV_Codigo") val uuid: String,
    @ColumnInfo(name = "OBR_Codigo") val obraId: Long,
    @ColumnInfo(name = "MAT_Codigo") val materialId: Long,
    @ColumnInfo(name = "MOV_Tipo") val tipo: TipoMovimiento,   // TEXT: "COMPRA" / "CONSUMO"
    @ColumnInfo(name = "MOV_Cantidad") val cantidad: Double,
    @ColumnInfo(name = "MOV_CostoTotalCentavos") val costoTotalCentavos: Long?,
    @ColumnInfo(name = "MOV_Proveedor") val proveedor: String?,
    @ColumnInfo(name = "MOV_Fecha") val fecha: Long,
    @ColumnInfo(name = "MOV_TextoFactura") val textoFactura: String?,
    @ColumnInfo(name = "USU_Codigo") val registradoPor: String,
    @ColumnInfo(name = "MOV_Sincronizado") val sincronizado: Boolean
)

/** Resultado de consulta (no es tabla): material de una obra con existencias calculadas. */
data class MaterialConStock(
    @ColumnInfo(name = "OBR_Codigo") val obraId: Long,
    @ColumnInfo(name = "MAT_Codigo") val materialId: Long,
    @ColumnInfo(name = "MAT_Nombre") val nombre: String,
    @ColumnInfo(name = "MAT_Categoria") val categoria: String,
    @ColumnInfo(name = "MAT_Unidad") val unidad: String,
    @ColumnInfo(name = "MAT_PrecioRefCentavos") val precioReferenciaCentavos: Long?,
    @ColumnInfo(name = "MAT_CodigoBarras") val codigoBarras: String?,
    @ColumnInfo(name = "EXI_Minimo") val minimo: Double,
    @ColumnInfo(name = "EXI_Existencias") val existencias: Double
)
