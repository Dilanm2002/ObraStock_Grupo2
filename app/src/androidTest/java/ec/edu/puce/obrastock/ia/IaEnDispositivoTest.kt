package ec.edu.puce.obrastock.ia

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import ec.edu.puce.obrastock.data.ia.ordenarPorFilas
import ec.edu.puce.obrastock.domain.usecase.ExtraerDatosFacturaUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * Edge AI en el dispositivo: corre los modelos REALES de ML Kit (incluidos en el APK)
 * sobre imágenes de prueba, sin internet, y pasa el resultado por la misma lógica que usa
 * la cámara (ordenarPorFilas + ExtraerDatosFacturaUseCase).
 */
@RunWith(AndroidJUnit4::class)
class IaEnDispositivoTest {

    private val contexto = InstrumentationRegistry.getInstrumentation().context

    private fun imagen(nombre: String): Bitmap =
        contexto.assets.open(nombre).use { BitmapFactory.decodeStream(it) }

    @Test
    fun ocrLeeProveedorFechaYTotalDeUnaFactura() {
        val reconocedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val texto = Tasks.await(reconocedor.process(InputImage.fromBitmap(imagen("factura_prueba.png"), 0)), 30, TimeUnit.SECONDS)
        reconocedor.close()

        val lineas = ordenarPorFilas(texto)
        val datos = ExtraerDatosFacturaUseCase(ZoneOffset.UTC)(lineas)

        assertEquals("FERRETERIA EL CONSTRUCTOR", datos.proveedor)
        assertEquals(LocalDate.of(2026, 10, 12), datos.fecha?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
        assertEquals(48_650L, datos.totalCentavos)
        assertTrue("La etiqueta y el monto deben quedar en la misma fila", lineas.any { "VALOR TOTAL" in it && "486,50" in it })
    }

    @Test
    fun lectorDeCodigosIdentificaElEan13DelMaterial() {
        val lector = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13).build()
        )
        val codigos = Tasks.await(lector.process(InputImage.fromBitmap(imagen("codigo_cemento.png"), 0)), 30, TimeUnit.SECONDS)
        lector.close()

        assertEquals("7861234500017", codigos.single().rawValue)
        assertEquals(Barcode.FORMAT_EAN_13, codigos.single().format)
    }
}
