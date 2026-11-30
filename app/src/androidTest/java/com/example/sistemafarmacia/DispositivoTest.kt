package com.example.sistemafarmacia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.sistemafarmacia.data.local.FarmaciaDatabase
import com.example.sistemafarmacia.data.repository.FarmaciaRepository
import com.example.sistemafarmacia.dispositivo.FotosProducto
import com.example.sistemafarmacia.model.Medicamento
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Fotografía sintética propia: prueba archivo, FileProvider y Room sin usar una cámara real. */
@RunWith(AndroidJUnit4::class)
class DispositivoTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private var actividad: ActivityScenario<MainActivity>? = null

    @Before fun exigirInstalacionAislada() {
        check(BuildConfig.APPLICATION_ID.endsWith(".pruebas") && contexto.packageName.endsWith(".pruebas")) {
            "Estas pruebas requieren la variante pruebas; no ejecutar sobre la app personal"
        }
        assertEquals(BuildConfig.APPLICATION_ID, contexto.packageName)
        actividad = ActivityScenario.launch(MainActivity::class.java).also { escenario ->
            escenario.onActivity { it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    @After fun cerrarActividad() { actividad?.close() }

    private fun abrirBase(nombre: String) = Room.databaseBuilder(contexto, FarmaciaDatabase::class.java, nombre)
        .addMigrations(
            FarmaciaDatabase.MIGRACION_1_3,
            FarmaciaDatabase.MIGRACION_3_4,
            FarmaciaDatabase.MIGRACION_4_5
        ).build()

    @Test fun jpegPropioSeRecuperaPorFileProviderDespuesDeReabrirRoom() = runBlocking {
        val nombreBase = "foto-test-" + UUID.randomUUID()
        var baseDatos = abrirBase(nombreBase)
        var archivo: File? = null
        try {
            var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(emptyList())
            repositorio.agregarMedicamento("admin", Medicamento(
                id = 0, nombre = "Producto con fotografía de prueba", descripcion = "Fixture sintética",
                precio = "$7.000", categoria = "Medicamentos"
            ))
            val id = repositorio.medicamentos.first().single().id
            val foto = FotosProducto.crearArchivo(contexto, id)
            archivo = foto
            val bitmap = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.rgb(20, 120, 100))
                foto.outputStream().use { salida ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, salida))
                }
            } finally {
                bitmap.recycle()
            }
            assertTrue(FotosProducto.esFotografiaValida(foto.absolutePath))
            val uri = FotosProducto.uri(contexto, foto)
            assertEquals("content", uri.scheme)
            assertEquals(contexto.packageName + ".fileprovider", uri.authority)
            contexto.contentResolver.openInputStream(uri).use { entrada ->
                assertNotNull(entrada)
                assertTrue(entrada!!.read() != -1)
            }
            repositorio.guardarFotoMedicamento("admin", id, uri.toString())

            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            val direccionGuardada = repositorio.observarFotosMedicamentos().first().getValue(id)
            assertEquals(uri.toString(), direccionGuardada)
            assertTrue(foto.isFile)
            assertTrue(FotosProducto.esFotografiaValida(foto.absolutePath))
            val miniatura = FotosProducto.leerMiniatura(contexto, direccionGuardada)
            assertNotNull("El URI guardado debe seguir resolviendo el JPEG privado", miniatura)
            assertEquals(24, miniatura!!.width)
            assertEquals(16, miniatura.height)
        } finally {
            baseDatos.close()
            FotosProducto.eliminarTemporal(contexto, archivo?.absolutePath)
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun fotoCorruptaUriAjenoYCapturaCanceladaTienenSalidaSegura() {
        val temporal = FotosProducto.crearArchivo(contexto, 999)
        val archivoFueraDeFotos = File.createTempFile("fixture_fuera_fotos_", ".jpg", contexto.cacheDir)
        try {
            val uri = FotosProducto.uri(contexto, temporal)
            assertFalse(FotosProducto.esFotografiaValida(temporal.absolutePath))
            assertNull(FotosProducto.leerMiniatura(contexto, uri.toString()))
            temporal.writeBytes("fixture sin contenido JPEG".toByteArray(Charsets.UTF_8))
            assertFalse(FotosProducto.esFotografiaValida(temporal.absolutePath))
            assertNull(FotosProducto.leerMiniatura(contexto, uri.toString()))
            val uriAjeno = uri.buildUpon().authority("otra.autoridad.de.pruebas").build()
            assertNull(FotosProducto.leerMiniatura(contexto, uriAjeno.toString()))

            // La cancelación elimina su temporal y respeta archivos fuera del directorio de fotos.
            FotosProducto.eliminarTemporal(contexto, archivoFueraDeFotos.absolutePath)
            assertTrue(archivoFueraDeFotos.exists())
            FotosProducto.eliminarTemporal(contexto, temporal.absolutePath)
            assertFalse(temporal.exists())
            assertFalse(FotosProducto.esFotografiaValida(temporal.absolutePath))
            assertNull(FotosProducto.leerMiniatura(contexto, uri.toString()))
            assertFalse(FotosProducto.esFotografiaValida(null))
        } finally {
            FotosProducto.eliminarTemporal(contexto, temporal.absolutePath)
            archivoFueraDeFotos.delete()
        }
    }
}
