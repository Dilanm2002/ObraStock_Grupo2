package ec.edu.puce.obrastock.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ec.edu.puce.obrastock.domain.model.Rol
import ec.edu.puce.obrastock.domain.model.Usuario
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sesion")

data class Tokens(val acceso: String, val refresco: String, val expiraEn: Long)

/**
 * Sesión persistente (DataStore): tokens del servidor, perfil y obra activa.
 * Sobrevive al cierre de la app y a la muerte del proceso.
 */
class SesionStore(context: Context) {

    private val store = context.applicationContext.dataStore

    @Volatile
    private var tokensEnMemoria: Tokens? = null

    val usuario: Flow<Usuario?> = store.data.map { p ->
        val id = p[USUARIO_ID] ?: return@map null
        Usuario(
            id = id,
            nombre = p[NOMBRE].orEmpty(),
            email = p[EMAIL].orEmpty(),
            rol = Rol.desde(p[ROL])
        )
    }

    val obraActivaId: Flow<Long?> = store.data.map { it[OBRA_ACTIVA] }

    /** Preferencia visual: true = Color Dinámico (Material You); false = paleta del diseño. */
    val colorDinamico: Flow<Boolean> = store.data.map { it[COLOR_DINAMICO] ?: false }

    suspend fun guardarColorDinamico(activo: Boolean) {
        store.edit { it[COLOR_DINAMICO] = activo }
    }

    /** Lectura síncrona para el interceptor de OkHttp (corre en un hilo de red, nunca en Main). */
    fun tokensActuales(): Tokens? = tokensEnMemoria ?: runBlocking {
        store.data.first().let { p ->
            val acceso = p[TOKEN_ACCESO] ?: return@let null
            Tokens(acceso, p[TOKEN_REFRESCO].orEmpty(), p[EXPIRA_EN] ?: 0L)
        }
    }.also { tokensEnMemoria = it }

    suspend fun guardarTokens(tokens: Tokens) {
        tokensEnMemoria = tokens
        store.edit {
            it[TOKEN_ACCESO] = tokens.acceso
            it[TOKEN_REFRESCO] = tokens.refresco
            it[EXPIRA_EN] = tokens.expiraEn
        }
    }

    suspend fun guardarUsuario(usuario: Usuario) {
        store.edit {
            it[USUARIO_ID] = usuario.id
            it[NOMBRE] = usuario.nombre
            it[EMAIL] = usuario.email
            it[ROL] = usuario.rol.name
        }
    }

    suspend fun usuarioActual(): Usuario? = usuario.first()

    suspend fun seleccionarObra(obraId: Long) {
        store.edit { it[OBRA_ACTIVA] = obraId }
    }

    /** Borra la sesión, pero conserva la preferencia de color del teléfono. */
    suspend fun limpiar() {
        tokensEnMemoria = null
        store.edit {
            val color = it[COLOR_DINAMICO]
            it.clear()
            if (color != null) it[COLOR_DINAMICO] = color
        }
    }

    private companion object {
        val TOKEN_ACCESO = stringPreferencesKey("token_acceso")
        val TOKEN_REFRESCO = stringPreferencesKey("token_refresco")
        val EXPIRA_EN = longPreferencesKey("expira_en")
        val USUARIO_ID = stringPreferencesKey("usuario_id")
        val NOMBRE = stringPreferencesKey("nombre")
        val EMAIL = stringPreferencesKey("email")
        val ROL = stringPreferencesKey("rol")
        val OBRA_ACTIVA = longPreferencesKey("obra_activa")
        val COLOR_DINAMICO = booleanPreferencesKey("color_dinamico")
    }
}
