package ec.edu.puce.obrastock.domain.model

/**
 * Reglas de autorización por rol. La app las usa para mostrar u ocultar acciones,
 * y el servidor aplica las mismas reglas con Row Level Security (servidor/esquema.sql),
 * así que no se pueden saltar modificando la app.
 */
object Permisos {

    fun puedeRegistrar(rol: Rol, tipo: TipoMovimiento): Boolean = when (rol) {
        Rol.ADMINISTRADOR, Rol.BODEGUERO -> true
        Rol.MAESTRO_OBRA -> tipo == TipoMovimiento.CONSUMO
    }

    fun tiposPermitidos(rol: Rol): List<TipoMovimiento> =
        TipoMovimiento.entries.filter { puedeRegistrar(rol, it) }

    fun puedeVerResumen(rol: Rol): Boolean = rol != Rol.MAESTRO_OBRA

    fun puedeAdministrar(rol: Rol): Boolean = rol == Rol.ADMINISTRADOR

    fun puedeEliminarMovimiento(rol: Rol): Boolean = rol == Rol.ADMINISTRADOR
}
