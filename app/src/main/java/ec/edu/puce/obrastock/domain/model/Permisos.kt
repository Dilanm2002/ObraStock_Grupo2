package ec.edu.puce.obrastock.domain.model

/**
 * Reglas de autorización por rol. La app las usa para mostrar u ocultar acciones,
 * y el servidor aplica las mismas reglas con Row Level Security (servidor/esquema.sql),
 * así que no se pueden saltar modificando la app.
 */
object Permisos {

    /**
     * Todos los roles registran compras y consumos: el administrador supervisa, el bodeguero
     * recibe y entrega material y el maestro de obra "compra y usa material a diario"
     * (perfiles de la presentación del proyecto).
     */
    @Suppress("UNUSED_PARAMETER")
    fun puedeRegistrar(rol: Rol, tipo: TipoMovimiento): Boolean = true

    fun tiposPermitidos(rol: Rol): List<TipoMovimiento> =
        TipoMovimiento.entries.filter { puedeRegistrar(rol, it) }

    fun puedeVerResumen(rol: Rol): Boolean = rol != Rol.MAESTRO_OBRA

    fun puedeAdministrar(rol: Rol): Boolean = rol == Rol.ADMINISTRADOR

    /** Dar de alta un material nuevo en el catálogo y en la bodega de su obra. */
    fun puedeCrearMaterial(rol: Rol): Boolean = rol == Rol.ADMINISTRADOR || rol == Rol.BODEGUERO

    fun puedeEliminarMovimiento(rol: Rol): Boolean = rol == Rol.ADMINISTRADOR
}
