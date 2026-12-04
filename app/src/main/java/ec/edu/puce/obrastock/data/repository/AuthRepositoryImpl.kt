package ec.edu.puce.obrastock.data.repository

import ec.edu.puce.obrastock.data.local.ObraStockDatabase
import ec.edu.puce.obrastock.data.local.SesionStore
import ec.edu.puce.obrastock.data.mapper.aDominio
import ec.edu.puce.obrastock.data.remote.ErrorRemoto
import ec.edu.puce.obrastock.data.remote.Filtro
import ec.edu.puce.obrastock.data.remote.NeonClient
import ec.edu.puce.obrastock.data.remote.dto.CredencialesDto
import ec.edu.puce.obrastock.data.remote.dto.CrearCuentaDto
import ec.edu.puce.obrastock.data.remote.dto.NuevoPerfilDto
import ec.edu.puce.obrastock.data.remote.dto.SesionDto
import ec.edu.puce.obrastock.data.remote.llamarApi
import ec.edu.puce.obrastock.data.sync.ProgramadorSincronizacion
import ec.edu.puce.obrastock.domain.model.Usuario
import ec.edu.puce.obrastock.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import retrofit2.Response

class AuthRepositoryImpl(
    private val neon: NeonClient,
    private val sesion: SesionStore,
    private val db: ObraStockDatabase,
    private val programador: ProgramadorSincronizacion,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AuthRepository {

    override val usuario: Flow<Usuario?> = sesion.usuario

    override suspend fun iniciarSesion(email: String, password: String): Result<Usuario> = llamarApi(io) {
        verificarConfiguracion()
        val respuesta = neon.auth.iniciarSesion(CredencialesDto(email.trim(), password))
        abrirSesion(respuesta, nombre = null) ?: throw ErrorRemoto("No se pudo abrir la sesión.")
    }

    override suspend fun crearCuenta(nombre: String, email: String, password: String): Result<Usuario?> =
        llamarApi(io) {
            verificarConfiguracion()
            val respuesta = neon.auth.crearCuenta(CrearCuentaDto(email.trim(), password, nombre.trim()))
            // null = la cuenta pide verificar el correo antes de entrar
            abrirSesion(respuesta, nombre = nombre.trim())
        }

    override suspend fun refrescarPerfil(): Result<Usuario> = llamarApi(io) {
        val actual = sesion.usuarioActual() ?: throw ErrorRemoto("No hay sesión iniciada")
        cargarPerfil(actual.id, actual.nombre, actual.email)
    }

    override suspend fun cerrarSesion() {
        withContext(io) {
            sesion.tokensActuales()?.let { t -> runCatching { neon.auth.cerrarSesion(t.refresco) } }
            programador.cancelar()
            db.clearAllTables() // los datos de una cuenta no deben verse en otra
            sesion.limpiar()
        }
    }

    /**
     * 1. Toma la cookie de sesión de la respuesta (Set-Cookie).
     * 2. Con ella obtiene el JWT para la Data API.
     * 3. Lee (o crea en el primer ingreso) el perfil en la tabla Usuarios.
     */
    private suspend fun abrirSesion(respuesta: Response<SesionDto>, nombre: String?): Usuario? {
        if (!respuesta.isSuccessful) throw HttpException(respuesta)
        val cookie = respuesta.headers().values("set-cookie")
            .firstOrNull { it.contains("session_token") }
            ?.substringBefore(";")
            ?: return null
        val cuenta = respuesta.body()?.user ?: throw ErrorRemoto("El servidor no devolvió el usuario")
        val tokens = neon.obtenerJwt(cookie) ?: throw ErrorRemoto("No se pudo obtener el token de acceso")
        sesion.guardarTokens(tokens)
        return cargarPerfil(cuenta.id, nombre ?: cuenta.name.orEmpty(), cuenta.email.orEmpty())
    }

    /** El perfil (USU_Nombre, USU_Rol) vive en la tabla Usuarios; si no existe, se crea como Maestro de obra. */
    private suspend fun cargarPerfil(usuarioId: String, nombre: String, email: String): Usuario {
        var perfil = neon.api.obtenerPerfil(Filtro.eq(usuarioId)).firstOrNull()
        if (perfil == null) {
            val creado = neon.api.crearPerfil(
                NuevoPerfilDto(usuarioId, nombre.ifBlank { email.substringBefore('@') }, email)
            )
            if (!creado.isSuccessful && creado.code() != 409) throw HttpException(creado)
            perfil = neon.api.obtenerPerfil(Filtro.eq(usuarioId)).firstOrNull()
                ?: throw ErrorRemoto("No se pudo crear tu perfil. Revisa que el script SQL esté ejecutado.")
        }
        val usuario = perfil.aDominio()
        sesion.guardarUsuario(usuario)
        return usuario
    }

    private fun verificarConfiguracion() {
        if (!neon.configurado) {
            throw ErrorRemoto("Falta configurar NEON_AUTH_URL y NEON_DATA_API_URL en local.properties.")
        }
    }
}
