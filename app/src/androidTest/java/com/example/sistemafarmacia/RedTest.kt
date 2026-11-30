package com.example.sistemafarmacia

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.sistemafarmacia.data.remote.DatosMedicamentoRemoto
import com.example.sistemafarmacia.data.remote.FarmaciaRemotaRepository
import com.example.sistemafarmacia.data.remote.TasaCambioRepository
import com.example.sistemafarmacia.model.Categorias
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

/** Integración real por Retrofit. Cada registro remoto de prueba lleva un nombre único. */
@RunWith(AndroidJUnit4::class)
class RedTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var actividad: ActivityScenario<MainActivity>

    @Before fun abrirSoloInstalacionDePruebas() {
        check(BuildConfig.APPLICATION_ID.endsWith(".pruebas") && contexto.packageName.endsWith(".pruebas")) {
            "Estas pruebas requieren la variante pruebas; no ejecutar sobre la app personal"
        }
        assertEquals(BuildConfig.APPLICATION_ID, contexto.packageName)
        actividad = ActivityScenario.launch(MainActivity::class.java).also { escenario ->
            escenario.onActivity { it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    @After fun cerrarActividad() {
        if (::actividad.isInitialized) actividad.close()
    }

    @Test(timeout = 90_000)
    fun retrofitConsultaCreaEditaYEliminaSoloSuRegistroRemoto(): Unit = runBlocking {
        // Evita que cambiar la configuración dirija esta escritura a un servidor diferente.
        assertEquals("6b0da56a895470b8a160a708.mockapi.io", Uri.parse(BuildConfig.URL_CATALOGO).host)
        val repositorio = FarmaciaRemotaRepository(BuildConfig.URL_CATALOGO)
        val iniciales = repositorio.obtener()
        assertTrue("Deben estar disponibles los diez medicamentos válidos del catálogo", iniciales.size >= 10)
        assertTrue(iniciales.all {
            it.id.isNotBlank() && it.nombre.isNotBlank() && it.precio > 0 && it.categoria in Categorias.disponibles
        })
        val idsIniciales = iniciales.map { it.id }.toSet()
        val nombrePropio = "Prueba remota " + UUID.randomUUID()
        val datos = DatosMedicamentoRemoto(
            nombre = nombrePropio,
            descripcion = "Registro creado únicamente por la prueba de integración Retrofit",
            precio = 1_000L,
            categoria = "Medicamentos"
        )
        var idPropio: String? = null
        try {
            val creado = repositorio.crear(datos)
            // La limpieza solo queda autorizada para un ID nuevo devuelto por este POST,
            // con el nombre único que acaba de enviar la prueba.
            if (creado.id.isNotBlank() && creado.id !in idsIniciales && creado.nombre == nombrePropio) {
                idPropio = creado.id
            }
            assertNotNull("El POST debe devolver el registro propio con un identificador nuevo", idPropio)
            assertEquals(1_000L, creado.precio)
            val consultado = repositorio.obtener().single { it.id == creado.id }
            assertEquals(nombrePropio, consultado.nombre)
            assertEquals(1_000L, consultado.precio)

            val actualizado = repositorio.editar(creado.id, datos.copy(precio = 1_250L))
            assertEquals(creado.id, actualizado.id)
            assertEquals(1_250L, actualizado.precio)
            // Otra instancia confirma que el cambio procede de la API, no de memoria local.
            val persistido = FarmaciaRemotaRepository(BuildConfig.URL_CATALOGO).obtener().single { it.id == creado.id }
            assertEquals(nombrePropio, persistido.nombre)
            assertEquals(1_250L, persistido.precio)
        } finally {
            val idParaEliminar = idPropio
            if (idParaEliminar != null) {
                withContext(NonCancellable) {
                    repositorio.eliminar(idParaEliminar)
                    val idsFinales = repositorio.obtener().map { it.id }.toSet()
                    assertFalse("El registro propio debe quedar eliminado", idParaEliminar in idsFinales)
                    assertTrue("Los registros anteriores deben conservarse", idsFinales.containsAll(idsIniciales))
                }
            }
        }
    }

    @Test(timeout = 90_000)
    fun segundaApiDevuelveTasaRealYLaCacheSeConservaEnOtraInstancia(): Unit = runBlocking {
        // Solo se limpia la caché de esta instalación .pruebas; no toca Room ni la app personal.
        assertTrue(contexto.getSharedPreferences("tasa_cambio_api", Context.MODE_PRIVATE).edit().clear().commit())
        val repositorio = TasaCambioRepository(contexto)
        val desdeApi = repositorio.obtener()
        assertFalse("La primera consulta debe provenir de Internet", desdeApi.desdeCache)
        assertTrue(desdeApi.copPorUsd.isFinite() && desdeApi.copPorUsd > 0)
        assertTrue(desdeApi.actualizacionUtc.isNotBlank())
        val formato = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).apply { isLenient = false }
        val posicion = ParsePosition(0)
        val fecha = formato.parse(desdeApi.actualizacionUtc, posicion)
        assertNotNull("La fecha recibida del proveedor debe ser una fecha UTC real", fecha)
        assertEquals(desdeApi.actualizacionUtc.length, posicion.index)
        assertTrue(fecha!!.time > 0)

        val desdeCache = repositorio.obtener()
        assertTrue(desdeCache.desdeCache)
        assertEquals(desdeApi.copPorUsd, desdeCache.copPorUsd, 0.0)
        assertEquals(desdeApi.actualizacionUtc, desdeCache.actualizacionUtc)
        val nuevaInstancia = TasaCambioRepository(contexto)
        val persistida = nuevaInstancia.ultimaGuardada()
        assertNotNull("La tasa debe recuperarse de las preferencias persistidas", persistida)
        assertEquals(desdeCache, persistida)
        val segundaInstanciaCache = nuevaInstancia.obtener()
        assertTrue(segundaInstanciaCache.desdeCache)
        assertEquals(desdeCache, segundaInstanciaCache)
    }
}
