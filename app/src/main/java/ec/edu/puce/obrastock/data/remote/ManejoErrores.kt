package ec.edu.puce.obrastock.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException

/** Error ya traducido a un mensaje que la persona entiende. */
class ErrorRemoto(mensaje: String, val codigoHttp: Int? = null) : Exception(mensaje)

/**
 * Ejecuta una llamada de red en el dispatcher indicado (Dispatchers.IO) y convierte
 * cualquier falla en Result.failure con un mensaje claro, en lugar de cerrar la app.
 */
suspend fun <T> llamarApi(io: CoroutineDispatcher, bloque: suspend () -> T): Result<T> =
    withContext(io) {
        try {
            Result.success(bloque())
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(ErrorRemoto("Sin conexión con el servidor. Revisa tu internet."))
        } catch (e: HttpException) {
            Result.failure(ErrorRemoto(traducir(e), e.code()))
        } catch (e: SerializationException) {
            Result.failure(ErrorRemoto("La respuesta del servidor no tiene el formato esperado."))
        } catch (e: ErrorRemoto) {
            Result.failure(e)
        }
    }

private val json = Json { ignoreUnknownKeys = true }

private fun traducir(e: HttpException): String {
    val cuerpo = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
    val obj: JsonObject? = runCatching { json.parseToJsonElement(cuerpo).jsonObject }.getOrNull()
    fun campo(nombre: String) = runCatching { obj?.get(nombre)?.jsonPrimitive?.content }.getOrNull()

    val codigoPg = campo("code")
    val texto = listOfNotNull(
        campo("message"), campo("code"), campo("error"), campo("error_description")
    ).joinToString(" ").lowercase()

    return when {
        // Neon Auth (Better Auth)
        "invalid_email_or_password" in texto || "invalid email or password" in texto -> "Correo o contraseña incorrectos."
        "email_not_verified" in texto -> "Confirma tu correo antes de iniciar sesión."
        "user_already_exists" in texto || "already exists" in texto -> "Ese correo ya tiene una cuenta."
        "password_too_short" in texto || "password is too short" in texto -> "La contraseña debe tener al menos 8 caracteres."
        "invalid_email" in texto -> "El correo no es válido."
        "missing_origin" in texto || "invalid origin" in texto -> "Activa \"Allow Localhost\" en Neon → Better Auth."
        // Neon Data API (PostgREST)
        codigoPg == "PGRST301" || codigoPg == "PGRST302" || "jwt" in texto -> "Tu sesión expiró. Vuelve a iniciar sesión."
        codigoPg == "42501" || e.code() == 403 -> "Tu rol no tiene permiso para esta acción."
        codigoPg == "23505" || e.code() == 409 -> "Ya existe un registro con ese nombre o código."
        codigoPg == "23503" -> "No se puede: hay datos que dependen de este registro."
        codigoPg == "23514" -> "Los datos no cumplen las reglas del servidor."
        e.code() == 401 -> "Tu sesión expiró. Vuelve a iniciar sesión."
        e.code() == 404 -> "El servidor no encontró el recurso (revisa que el script SQL esté ejecutado)."
        e.code() == 429 -> "Demasiados intentos. Espera un momento."
        e.code() >= 500 -> "El servidor tuvo un problema (${e.code()}). Intenta más tarde."
        else -> "El servidor rechazó la operación (${e.code()})."
    }
}
