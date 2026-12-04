package ec.edu.puce.obrastock.data.remote

import android.util.Base64
import ec.edu.puce.obrastock.BuildConfig
import ec.edu.puce.obrastock.data.local.SesionStore
import ec.edu.puce.obrastock.data.local.Tokens
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Clientes Retrofit contra Neon:
 *  - AuthApi      → Neon Auth (Better Auth): iniciar sesión, crear cuenta, obtener el JWT.
 *  - ObraStockApi → Neon Data API (compatible con PostgREST): las tablas, con el JWT del usuario.
 *
 * Flujo de identidad: el login devuelve una cookie de sesión (válida 7 días). Con ella,
 * GET /get-session entrega en la cabecera "set-auth-jwt" un JWT de 15 minutos que la
 * Data API valida para aplicar Row Level Security. Al vencer, se pide otro con la cookie.
 * Las URL salen de local.properties (no se suben a GitHub).
 */
class NeonClient(private val sesion: SesionStore) {

    val json = Json { ignoreUnknownKeys = true }

    private val urlAuth = BuildConfig.NEON_AUTH_URL.trimEnd('/')
    private val urlDatos = BuildConfig.NEON_DATA_API_URL.trimEnd('/')

    // En debug registra también el cuerpo (para ver el motivo exacto de un error del servidor),
    // pero nunca el token ni la cookie de sesión
    private val registro = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader("Cookie")
        redactHeader("Set-Cookie")
        redactHeader("set-auth-jwt")
    }

    /** Neon Auth exige una cabecera Origin; "Allow Localhost" está activo en la consola. */
    private val clienteAuth: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { cadena ->
            cadena.proceed(cadena.request().newBuilder().header("Origin", ORIGEN).build())
        }
        .addInterceptor(registro)
        .build()

    val auth: AuthApi = Retrofit.Builder()
        .baseUrl("$urlAuth/")
        .client(clienteAuth)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(AuthApi::class.java)

    private val clienteApi: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(InterceptorToken())
        .authenticator(RenovarAlRecibir401())
        .addInterceptor(registro)
        .build()

    val api: ObraStockApi = Retrofit.Builder()
        .baseUrl("$urlDatos/")
        .client(clienteApi)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ObraStockApi::class.java)

    val configurado: Boolean get() = urlAuth.startsWith("https://") && urlDatos.startsWith("https://")

    /**
     * Con la cookie de sesión pide un JWT nuevo (GET /get-session → cabecera set-auth-jwt).
     * Devuelve null si la sesión ya no es válida.
     */
    suspend fun obtenerJwt(cookie: String): Tokens? {
        val respuesta = auth.obtenerSesion(cookie)
        val jwt = respuesta.headers()["set-auth-jwt"]?.trim()
        if (!respuesta.isSuccessful || jwt.isNullOrBlank()) return null
        return Tokens(acceso = jwt, refresco = cookie, expiraEn = expiracionDe(jwt))
    }

    /** Lee el claim "exp" (segundos) del JWT; si no se puede, asume 15 minutos. */
    private fun expiracionDe(jwt: String): Long = runCatching {
        val carga = jwt.split(".")[1]
        val texto = String(Base64.decode(carga, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
        json.parseToJsonElement(texto).jsonObject["exp"]!!.jsonPrimitive.long
    }.getOrElse { System.currentTimeMillis() / 1000 + 900 }

    /** Agrega el JWT del usuario; si está por vencer, lo renueva antes de la petición. */
    private inner class InterceptorToken : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            var tokens = sesion.tokensActuales()
            val ahora = System.currentTimeMillis() / 1000
            if (tokens != null && tokens.expiraEn - ahora < 60) {
                tokens = renovar(tokens) ?: tokens
            }
            val respuesta = chain.proceed(conToken(chain.request(), tokens?.acceso))
            // Un JWT recién vencido puede llegar como 403: se renueva una vez y se repite.
            // Si el 403 es un permiso real (RLS), el reintento vuelve a fallar y se informa.
            if (respuesta.code == 403 && tokens != null) {
                val nuevos = renovar(tokens)
                if (nuevos != null && nuevos.acceso != tokens.acceso) {
                    respuesta.close()
                    return chain.proceed(conToken(chain.request(), nuevos.acceso))
                }
            }
            return respuesta
        }
    }

    /** Si la Data API responde 401, renueva el JWT una vez y repite la petición. */
    private inner class RenovarAlRecibir401 : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            if (response.priorResponse != null) return null // ya se reintentó
            val tokens = sesion.tokensActuales() ?: return null
            val nuevos = renovar(tokens) ?: return null
            return conToken(response.request, nuevos.acceso)
        }
    }

    private fun conToken(peticion: Request, jwt: String?): Request =
        if (jwt == null) peticion
        else peticion.newBuilder().header("Authorization", "Bearer $jwt").build()

    private val candado = Any()

    /** Una sola renovación a la vez; si otro hilo ya renovó, se usa ese token. */
    private fun renovar(viejos: Tokens): Tokens? = synchronized(candado) {
        val actuales = sesion.tokensActuales()
        if (actuales != null && actuales.acceso != viejos.acceso) return actuales
        runCatching {
            runBlocking {
                obtenerJwt(viejos.refresco)?.also { sesion.guardarTokens(it) }
            }
        }.getOrNull()
    }

    companion object {
        const val ORIGEN = "http://localhost"
    }
}
