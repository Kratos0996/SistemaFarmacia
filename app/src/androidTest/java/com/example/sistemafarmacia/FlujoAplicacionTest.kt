package com.example.sistemafarmacia

import android.content.Intent
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sistemafarmacia.data.local.FarmaciaDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlujoAplicacionTest {
    @get:Rule val interfaz = createAndroidComposeRule<MainActivity>()
    private var nombreProductoCreado: String? = null
    private val contexto get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dao get() = FarmaciaDatabase.obtenerInstancia(contexto).farmaciaDao()

    @Before fun comprobarInstalacionDePruebas() {
        check(contexto.packageName.endsWith(".pruebas")) { "Usa la variante pruebas para proteger los datos personales" }
        interfaz.activityRule.scenario.onActivity { actividad ->
            actividad.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                actividad.window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            }
        }
    }

    @After fun retirarSoloProductoDeEstaPrueba() {
        runBlocking {
            val nombre = nombreProductoCreado ?: return@runBlocking
            dao.observarMedicamentos().first().find { it.nombre == nombre }?.let { dao.eliminarMedicamento(it.id) }
        }
    }

    private fun listaVertical() = interfaz.onNode(
        hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    )
    private fun esperarTexto(texto: String) {
        interfaz.waitUntil(30_000) { interfaz.onAllNodesWithText(texto, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun campo(etiqueta: String) = interfaz.onNode(hasSetTextAction() and hasText(etiqueta))
    private fun entrar(usuario: String, contrasena: String) {
        esperarTexto("Iniciar sesión")
        campo("Usuario").performTextReplacement(usuario)
        campo("Contraseña").performTextReplacement(contrasena)
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Iniciar sesión", ignoreCase = true).performScrollTo().performClick()
        esperarTexto(if (usuario == "admin") "Panel de administración" else "Catálogo")
    }
    private fun salir() {
        interfaz.onNodeWithText("Perfil").performClick()
        interfaz.onNodeWithText("Cerrar Sesión", ignoreCase = true).performScrollTo().performClick()
        esperarTexto("Iniciar sesión")
    }

    @Test fun accesoRolesRotacionYCierreDeSesion() {
        esperarTexto("Iniciar sesión")
        interfaz.onNodeWithText("Inventario").assertDoesNotExist()
        interfaz.onNodeWithText("Iniciar sesión", ignoreCase = true).performScrollTo().performClick()
        esperarTexto("Por favor ingresa el usuario y la contraseña")
        campo("Usuario").performTextReplacement("admin")
        val contrasena = campo("Contraseña")
        contrasena.performTextReplacement("incorrecta")
        contrasena.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        interfaz.onNodeWithContentDescription("Mostrar contraseña").performClick()
        contrasena.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { accion ->
            val resultados = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            accion(resultados)
            org.junit.Assert.assertEquals("incorrecta", resultados.single().layoutInput.text.text)
        }
        interfaz.onNodeWithContentDescription("Ocultar contraseña").performClick()
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Iniciar sesión", ignoreCase = true).performScrollTo().performClick()
        esperarTexto("Usuario o contraseña incorrectos")
        contrasena.performTextReplacement("Farmacia123!")
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Iniciar sesión", ignoreCase = true).performScrollTo().performClick()
        esperarTexto("Panel de administración")
        interfaz.onNodeWithText("Carrito").assertDoesNotExist()
        interfaz.onNodeWithText("Precios").assertDoesNotExist()
        interfaz.onNodeWithText("Inventario").performClick()
        esperarTexto("Gestión de Inventario")
        interfaz.activityRule.scenario.recreate()
        esperarTexto("Gestión de Inventario")
        interfaz.onNodeWithText("Iniciar sesión", ignoreCase = true).assertDoesNotExist()
        salir()
        interfaz.onNodeWithText("Inventario").assertDoesNotExist()
        val intento = Intent(interfaz.activity, MainActivity::class.java)
        Espresso.pressBackUnconditionally()
        ActivityScenario.launch<MainActivity>(intento).use {
            esperarTexto("Iniciar sesión")
            interfaz.onNodeWithText("Inventario").assertDoesNotExist()
        }
    }

    @Test fun registroClienteYCarritosSeparados() {
        entrar("cliente", "Cliente123!")
        interfaz.onNodeWithText("Inventario").assertDoesNotExist()
        interfaz.onNodeWithText("En línea").assertDoesNotExist()
        runBlocking { dao.vaciarCarrito("cliente") }
        val producto = "Paracetamol 500mg"
        listaVertical().performScrollToNode(hasContentDescription("Agregar $producto"))
        interfaz.onNodeWithContentDescription("Agregar $producto").assertIsDisplayed().performClick()
        interfaz.waitUntil(10_000) {
            runBlocking { dao.observarCarrito("cliente").first().any { it.medicamentoId == 1 && it.quantity > 0 } }
        }
        interfaz.onNodeWithText("Carrito").performClick()
        esperarTexto(producto)
        salir()
        interfaz.onNodeWithText("Crear una cuenta de cliente").performScrollTo().performClick()
        esperarTexto("Crear nueva cuenta")
        val nombre = "cliente${System.currentTimeMillis()}"
        campo("Usuario").performTextReplacement(nombre)
        campo("Nombre completo").performTextReplacement("Cliente de prueba")
        campo("Correo electrónico").performTextReplacement("$nombre@example.test")
        campo("Contraseña").performTextReplacement("Clave123!")
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Crear cuenta", ignoreCase = true).performScrollTo().performClick()
        esperarTexto("Catálogo")
        interfaz.onNodeWithText("Inventario").assertDoesNotExist()
        interfaz.onNodeWithText("Carrito").performClick()
        esperarTexto("Tu carrito de compras está vacío")
        interfaz.onNodeWithText(producto).assertDoesNotExist()
        salir()
        entrar("cliente", "Cliente123!")
        interfaz.onNodeWithText("Carrito").performClick()
        esperarTexto(producto)
        interfaz.activityRule.scenario.recreate()
        esperarTexto(producto)
        interfaz.onNodeWithText("Inventario").assertDoesNotExist()
    }

    @Test fun inventarioBusquedaFotosYEliminacion() {
        entrar("admin", "Farmacia123!")
        val nombre = "Prueba UI ${System.currentTimeMillis()}"
        nombreProductoCreado = nombre
        interfaz.onNodeWithText("Inventario").performClick()
        esperarTexto("Gestión de Inventario")
        interfaz.onNodeWithText("Nuevo Producto", useUnmergedTree = true).performClick()
        interfaz.onNodeWithText("Guardar").performClick()
        esperarTexto("El nombre del producto es obligatorio")
        campo("Nombre del Producto").performTextInput(nombre)
        campo("Precio (sin puntos ni símbolo)").performTextInput("0")
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Guardar").performClick()
        esperarTexto("El precio debe ser un número entero positivo")
        campo("Precio (sin puntos ni símbolo)").performTextReplacement("7000")
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Guardar").performClick()
        listaVertical().performScrollToNode(hasText(nombre))
        interfaz.onNodeWithContentDescription("Editar $nombre").performClick()
        campo("Precio (sin puntos ni símbolo)").performTextReplacement("9000")
        Espresso.closeSoftKeyboard()
        interfaz.onNodeWithText("Guardar").performClick()
        salir()
        entrar("cliente", "Cliente123!")
        interfaz.onNode(hasSetTextAction()).performTextInput(nombre)
        Espresso.closeSoftKeyboard()
        interfaz.onNode(hasText("Vitaminas") and hasClickAction()).performClick()
        esperarTexto("No se encontraron productos disponibles")
        interfaz.onNode(hasText("Vitaminas") and hasClickAction()).performClick()
        interfaz.onNode(hasText("Medicamentos") and hasClickAction()).performClick()
        listaVertical().performScrollToNode(hasText(nombre))
        interfaz.onNode(hasText(nombre) and !hasSetTextAction()).assertExists()
        interfaz.onNodeWithContentDescription("Agregar $nombre").performClick()
        interfaz.onNodeWithText("Carrito").performClick()
        listaVertical().performScrollToNode(hasText(nombre))
        interfaz.onNodeWithContentDescription("Aumentar cantidad de $nombre").performClick()
        interfaz.onNodeWithContentDescription("Disminuir cantidad de $nombre").performClick()
        salir()
        entrar("admin", "Farmacia123!")
        interfaz.onNodeWithText("Inventario").performClick()
        listaVertical().performScrollToNode(hasText(nombre))
        interfaz.onNodeWithContentDescription("Eliminar $nombre").performClick()
        interfaz.onNodeWithText("Eliminar").performClick()
        interfaz.waitUntil(10_000) {
            runBlocking { dao.observarMedicamentos().first().none { it.nombre == nombre } }
        }
        salir()
        entrar("cliente", "Cliente123!")
        interfaz.onNodeWithText("Carrito").performClick()
        interfaz.onNodeWithText(nombre).assertDoesNotExist()
    }
}
