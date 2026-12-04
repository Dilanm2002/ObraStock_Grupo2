package ec.edu.puce.obrastock.data.mapper

import ec.edu.puce.obrastock.data.local.entity.ExistenciaObraEntity
import ec.edu.puce.obrastock.data.local.entity.MaterialConStock
import ec.edu.puce.obrastock.data.local.entity.MaterialEntity
import ec.edu.puce.obrastock.data.local.entity.MovimientoEntity
import ec.edu.puce.obrastock.data.local.entity.ObraEntity
import ec.edu.puce.obrastock.data.remote.dto.ExistenciaDto
import ec.edu.puce.obrastock.data.remote.dto.MaterialDto
import ec.edu.puce.obrastock.data.remote.dto.MovimientoDto
import ec.edu.puce.obrastock.data.remote.dto.ObraDto
import ec.edu.puce.obrastock.data.remote.dto.PerfilDto
import ec.edu.puce.obrastock.domain.model.Material
import ec.edu.puce.obrastock.domain.model.MaterialEnBodega
import ec.edu.puce.obrastock.domain.model.Movimiento
import ec.edu.puce.obrastock.domain.model.Obra
import ec.edu.puce.obrastock.domain.model.PrecioReferencia
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.TipoMovimiento
import ec.edu.puce.obrastock.domain.model.Usuario

// ---------- Room → dominio ----------

fun ObraEntity.aDominio() = Obra(id = idRemoto, nombre = nombre, ubicacion = ubicacion)

fun MaterialConStock.aDominio() = MaterialEnBodega(
    material = Material(
        id = materialId,
        nombre = nombre,
        categoria = categoria,
        unidad = unidad,
        precioReferenciaCentavos = precioReferenciaCentavos,
        codigoBarras = codigoBarras
    ),
    obraId = obraId,
    existencias = existencias,
    minimo = minimo
)

fun MovimientoEntity.aDominio() = Movimiento(
    id = localId,
    uuid = uuid,
    obraId = obraId,
    materialId = materialId,
    tipo = tipo,
    cantidad = cantidad,
    costoTotalCentavos = costoTotalCentavos,
    proveedor = proveedor,
    fecha = fecha,
    textoFactura = textoFactura,
    registradoPor = registradoPor,
    sincronizado = sincronizado
)

// ---------- dominio → Room ----------

fun Movimiento.aEntidad() = MovimientoEntity(
    localId = id,
    uuid = uuid,
    obraId = obraId,
    materialId = materialId,
    tipo = tipo,
    cantidad = cantidad,
    costoTotalCentavos = costoTotalCentavos,
    proveedor = proveedor,
    fecha = fecha,
    textoFactura = textoFactura,
    registradoPor = registradoPor,
    sincronizado = sincronizado
)

// ---------- API → Room / dominio ----------

fun ObraDto.aEntidad() = ObraEntity(idRemoto = id, nombre = nombre, ubicacion = ubicacion)
fun ObraDto.aDominio() = Obra(id = id, nombre = nombre, ubicacion = ubicacion)

fun MaterialDto.aEntidad() = MaterialEntity(
    idRemoto = id,
    nombre = nombre,
    categoria = categoria,
    unidad = unidad,
    precioReferenciaCentavos = precioReferenciaCentavos,
    codigoBarras = codigoBarras
)

fun MaterialDto.aDominio() = Material(
    id = id,
    nombre = nombre,
    categoria = categoria,
    unidad = unidad,
    precioReferenciaCentavos = precioReferenciaCentavos,
    codigoBarras = codigoBarras
)

fun MaterialDto.aPrecioReferencia() = PrecioReferencia(
    materialId = id,
    nombre = nombre,
    precioCentavos = precioReferenciaCentavos,
    actualizado = actualizadoEn.take(10)
)

fun ExistenciaDto.aEntidad() = ExistenciaObraEntity(obraId = obraId, materialId = materialId, minimo = minimo)

fun PerfilDto.aDominio() = Usuario(id = id, nombre = nombre, email = email, rol = Rol.desde(rol))

fun MovimientoDto.aEntidad() = MovimientoEntity(
    uuid = id,
    obraId = obraId,
    materialId = materialId,
    tipo = if (tipo == TipoMovimiento.COMPRA.name) TipoMovimiento.COMPRA else TipoMovimiento.CONSUMO,
    cantidad = cantidad,
    costoTotalCentavos = costoTotalCentavos,
    proveedor = proveedor,
    fecha = fecha,
    textoFactura = textoFactura,
    registradoPor = registradoPor,
    sincronizado = true
)

fun MovimientoEntity.aDto() = MovimientoDto(
    id = uuid,
    obraId = obraId,
    materialId = materialId,
    tipo = tipo.name,
    cantidad = cantidad,
    costoTotalCentavos = costoTotalCentavos,
    proveedor = proveedor,
    fecha = fecha,
    textoFactura = textoFactura,
    registradoPor = registradoPor
)
