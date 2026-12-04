package ec.edu.puce.obrastock.data.remote

import ec.edu.puce.obrastock.data.remote.dto.MaterialDto
import ec.edu.puce.obrastock.data.remote.dto.MovimientoDto
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Contrato de la API REST (Neon Data API / PostgREST) probado contra un servidor HTTP local
 * (MockWebServer): verbos, rutas, filtros, cabeceras y el JSON con los seudónimos de tabla.
 */
class ObraStockApiTest {

    private lateinit var servidor: MockWebServer
    private lateinit var api: ObraStockApi
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        servidor = MockWebServer().apply { start() }
        api = Retrofit.Builder()
            .baseUrl(servidor.url("/rest/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ObraStockApi::class.java)
    }

    @After
    fun tearDown() = runCatching { servidor.shutdown() }.let { }

    private fun responder(cuerpo: String, codigo: Int = 200) =
        servidor.enqueue(MockResponse().setResponseCode(codigo).setHeader("Content-Type", "application/json").setBody(cuerpo))

    @Test
    fun `GET materiales lee el JSON con los seudonimos MAT_`() = runTest {
        responder(
            """[{"MAT_Codigo":1,"MAT_Nombre":"Cemento","MAT_Categoria":"Cemento","MAT_Unidad":"sacos",
               "MAT_PrecioRefCentavos":850,"MAT_CodigoBarras":"7861234500011",
               "MAT_FechaActualizacion":"2026-11-30T10:00:00Z","columna_nueva":"se ignora"}]"""
        )

        val materiales = api.listarMateriales()

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertTrue(peticion.path!!.startsWith("/rest/v1/Materiales?select=*&order=MAT_Nombre"))
        assertEquals(1, materiales.size)
        assertEquals("Cemento", materiales[0].nombre)
        assertEquals(850L, materiales[0].precioReferenciaCentavos)
        assertEquals("7861234500011", materiales[0].codigoBarras)
    }

    @Test
    fun `POST movimientos envia el lote idempotente`() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(201))
        val mov = MovimientoDto(
            id = "3f1c2a9e-0000-4000-8000-000000000001", obraId = 2, materialId = 1, tipo = "COMPRA",
            cantidad = 40.0, costoTotalCentavos = 48_650, proveedor = "Ferretería El Constructor",
            fecha = 1_796_000_000_000, textoFactura = null, registradoPor = "u-1"
        )

        val respuesta = api.enviarMovimientos(listOf(mov))

        val peticion = servidor.takeRequest()
        assertEquals("POST", peticion.method)
        assertEquals("/rest/v1/Movimientos", peticion.path)
        assertEquals("resolution=ignore-duplicates,return=minimal", peticion.getHeader("Prefer"))
        val enviado = json.parseToJsonElement(peticion.body.readUtf8()).jsonArray[0].jsonObject
        assertEquals("3f1c2a9e-0000-4000-8000-000000000001", enviado["MOV_Codigo"]!!.jsonPrimitive.content)
        assertEquals("COMPRA", enviado["MOV_Tipo"]!!.jsonPrimitive.content)
        assertEquals("48650", enviado["MOV_CostoTotalCentavos"]!!.jsonPrimitive.content)
        assertTrue(respuesta.isSuccessful)
    }

    @Test
    fun `PUT reemplaza el material filtrando por su codigo`() = runTest {
        val material = MaterialDto(1, "Cemento", "Cemento", "sacos", 900, "7861234500011", "2026-11-30T10:00:00Z")
        responder(json.encodeToString(MaterialDto.serializer(), material).let { "[$it]" })

        val actualizado = api.reemplazarMaterial(Filtro.eq(1), material)

        val peticion = servidor.takeRequest()
        assertEquals("PUT", peticion.method)
        assertEquals("/rest/v1/Materiales?MAT_Codigo=eq.1", peticion.path)
        assertEquals(900L, actualizado.single().precioReferenciaCentavos)
    }

    @Test
    fun `DELETE de un movimiento usa el filtro de PostgREST`() = runTest {
        responder("[]")

        val borrados = api.eliminarMovimiento(Filtro.eq("3f1c2a9e"))

        val peticion = servidor.takeRequest()
        assertEquals("DELETE", peticion.method)
        assertEquals("/rest/v1/Movimientos?MOV_Codigo=eq.3f1c2a9e", peticion.path)
        assertTrue(borrados.isEmpty())
    }

    @Test
    fun `GET existencias con material embebido y filtro in`() = runTest {
        responder(
            """[{"OBR_Codigo":2,"MAT_Codigo":1,"EXI_Minimo":20.0,
               "Materiales":{"MAT_Codigo":1,"MAT_Nombre":"Cemento","MAT_Categoria":"Cemento","MAT_Unidad":"sacos",
               "MAT_PrecioRefCentavos":null,"MAT_CodigoBarras":null,"MAT_FechaActualizacion":"2026-11-30T10:00:00Z"}}]"""
        )

        val existencias = api.listarExistencias(Filtro.enLista(listOf(2, 3)))

        val peticion = servidor.takeRequest()
        assertEquals("in.(2,3)", peticion.requestUrl!!.queryParameter("OBR_Codigo"))
        assertEquals("Cemento", existencias.single().materiales!!.nombre)
        assertNull(existencias.single().materiales!!.precioReferenciaCentavos)
    }

    @Test
    fun `un JWT vencido se traduce a un mensaje en espanol`() = runTest {
        responder("""{"code":"PGRST301","message":"JWT expired"}""", codigo = 401)

        val resultado = llamarApi(StandardTestDispatcher(testScheduler)) { api.listarObras() }

        val error = resultado.exceptionOrNull() as ErrorRemoto
        assertEquals(401, error.codigoHttp)
        assertEquals("Tu sesión expiró. Vuelve a iniciar sesión.", error.message)
    }

    @Test
    fun `sin permiso por rol el RLS responde 403 y se explica`() = runTest {
        responder("""{"code":"42501","message":"new row violates row-level security policy"}""", codigo = 403)

        val resultado = llamarApi(StandardTestDispatcher(testScheduler)) { api.listarObras() }

        assertEquals("Tu rol no tiene permiso para esta acción.", resultado.exceptionOrNull()!!.message)
    }

    @Test
    fun `sin conexion no se cierra la app`() = runTest {
        servidor.shutdown()

        val resultado = llamarApi(StandardTestDispatcher(testScheduler)) { api.listarObras() }

        assertFalse(resultado.isSuccess)
        assertEquals("Sin conexión con el servidor. Revisa tu internet.", resultado.exceptionOrNull()!!.message)
    }
}
