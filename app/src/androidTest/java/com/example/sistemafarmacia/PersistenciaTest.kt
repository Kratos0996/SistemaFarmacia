package com.example.sistemafarmacia

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.sistemafarmacia.data.local.CartItemEntity
import com.example.sistemafarmacia.data.local.FarmaciaDatabase
import com.example.sistemafarmacia.data.local.FotoMedicamentoEntity
import com.example.sistemafarmacia.data.local.UserEntity
import com.example.sistemafarmacia.data.repository.FarmaciaRepository
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.model.Rol
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest
import java.util.UUID

// Bases aisladas y variante .pruebas: nunca modifica la instalación de uso personal.
@RunWith(AndroidJUnit4::class)
class PersistenciaTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var actividad: ActivityScenario<MainActivity>

    @Before fun abrirActividadDePruebas() {
        check(contexto.packageName.endsWith(".pruebas")) {
            "Estas pruebas requieren la variante pruebas; no ejecutar sobre la app personal"
        }
        // Mantiene el proceso visible en equipos que restringen tareas en segundo plano.
        actividad = ActivityScenario.launch(MainActivity::class.java).also { escenario ->
            escenario.onActivity { it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    @After fun cerrarActividad() {
        if (::actividad.isInitialized) actividad.close()
    }

    private fun abrirBase(nombreBase: String) = Room.databaseBuilder(contexto, FarmaciaDatabase::class.java, nombreBase)
        .addMigrations(
            FarmaciaDatabase.MIGRACION_1_3,
            FarmaciaDatabase.MIGRACION_3_4,
            FarmaciaDatabase.MIGRACION_4_5
        ).build()

    private fun medicamentoPrueba(id: Int = 0) =
        Medicamento(id, "Producto prueba", "Descripción", "$7.000", categoria = "Vitaminas")

    private suspend fun debeRechazar(operacion: suspend () -> Unit) {
        val error = runCatching { operacion() }.exceptionOrNull()
        assertTrue("Debe rechazar la operación con una validación comprensible",
            error is IllegalArgumentException || error is IllegalStateException)
        assertFalse(error!!.message.isNullOrBlank())
    }

    @Test fun catalogoVacioYDosUsuariosDemoSeConservanAlReabrir() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        var baseDatos = abrirBase(nombreBase)
        try {
            var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
            assertTrue(repositorio.autenticarUsuario("", "").isFailure)
            assertTrue(repositorio.autenticarUsuario("admin", "incorrecta").isFailure)
            val admin = repositorio.autenticarUsuario(" admin ", "Farmacia123!").getOrThrow()
            val cliente = repositorio.autenticarUsuario("cliente", "Cliente123!").getOrThrow()
            assertEquals(Rol.ADMINISTRADOR, admin.rol)
            assertEquals(Rol.CLIENTE, cliente.rol)
            val hashAdmin = baseDatos.farmaciaDao().buscarUsuario("admin")!!.passwordHash
            val hashCliente = baseDatos.farmaciaDao().buscarUsuario("cliente")!!.passwordHash
            assertTrue(hashAdmin.startsWith("pbkdf2_sha1$"))
            assertTrue(hashCliente.startsWith("pbkdf2_sha1$"))
            assertNotEquals("Farmacia123!", hashAdmin)
            assertNotEquals("Cliente123!", hashCliente)
            repositorio.eliminarMedicamento("admin", 1)

            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
            assertTrue(repositorio.medicamentos.first().isEmpty())
            assertEquals("true", baseDatos.farmaciaDao().obtenerMetadato("initial_data_seeded"))
            assertEquals(hashAdmin, baseDatos.farmaciaDao().buscarUsuario("admin")!!.passwordHash)
            assertEquals(hashCliente, baseDatos.farmaciaDao().buscarUsuario("cliente")!!.passwordHash)
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun medicamentosCarritoConcurrenteYPedidoDelClienteSeConservan() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        var baseDatos = abrirBase(nombreBase)
        try {
            var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(emptyList())
            repositorio.agregarMedicamento("admin", medicamentoPrueba())
            val medicamento = repositorio.medicamentos.first().single()
            repositorio.actualizarMedicamento("admin", medicamento.copy(nombre = "Nombre editado", precio = "$9.000"))
            coroutineScope { repeat(25) { launch { repositorio.aumentarCantidad("cliente", medicamento.id) } } }
            assertEquals(25, repositorio.observarCantidadesCarrito("cliente").first()[medicamento.id])
            repositorio.disminuirCantidad("cliente", medicamento.id)

            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            assertEquals("Nombre editado", repositorio.medicamentos.first().single().nombre)
            assertEquals(24, repositorio.observarCantidadesCarrito("cliente").first()[medicamento.id])
            repositorio.registrarPedido("cliente", "Dirección prueba")
            assertTrue(repositorio.observarCantidadesCarrito("cliente").first().isEmpty())
            val pedido = repositorio.observarPedidos("cliente").first().single()
            assertEquals("cliente", pedido.nombreUsuario)
            assertEquals("$216.000", pedido.total)
            assertEquals("Nombre editado x24", pedido.resumenProductos)
            assertTrue(repositorio.observarPedidos("admin").first().isEmpty())

            repositorio.aumentarCantidad("cliente", medicamento.id)
            repositorio.eliminarMedicamento("admin", medicamento.id)
            assertTrue(repositorio.observarCantidadesCarrito("cliente").first().isEmpty())
            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            assertTrue(repositorio.medicamentos.first().isEmpty())
            assertEquals("$216.000", repositorio.observarPedidos("cliente").first().single().total)
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun clientesConservanCarritosSeparadosAlCambiarDeCuentaYReiniciar() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        var baseDatos = abrirBase(nombreBase)
        try {
            var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
            val segundo = repositorio.registrarUsuario(
                "otro_cliente", "Otra persona", "otra@example.test", "OtraClave123!"
            ).getOrThrow()
            val primero = repositorio.autenticarUsuario("cliente", "Cliente123!").getOrThrow()
            repeat(3) { repositorio.aumentarCantidad(primero.nombreUsuario, 1) }
            repositorio.aumentarCantidad(segundo.nombreUsuario, 1)
            assertEquals(mapOf(1 to 3), repositorio.observarCantidadesCarrito("cliente").first())
            assertEquals(mapOf(1 to 1), repositorio.observarCantidadesCarrito("otro_cliente").first())
            assertTrue(repositorio.observarCantidadesCarrito("admin").first().isEmpty())

            // Cambiar de sesión no cambia la propiedad de los registros de Room.
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            val nuevoAcceso = repositorio.autenticarUsuario("otro_cliente", "OtraClave123!").getOrThrow()
            repositorio.registrarPedido(nuevoAcceso.nombreUsuario, "Dirección de la otra persona")
            assertTrue(repositorio.observarCantidadesCarrito("otro_cliente").first().isEmpty())
            assertEquals(mapOf(1 to 3), repositorio.observarCantidadesCarrito("cliente").first())
            assertEquals("$7.000", repositorio.observarPedidos("otro_cliente").first().single().total)
            assertTrue(repositorio.observarPedidos("cliente").first().isEmpty())

            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            assertEquals(mapOf(1 to 3), repositorio.observarCantidadesCarrito("cliente").first())
            assertTrue(repositorio.observarCantidadesCarrito("otro_cliente").first().isEmpty())
            assertEquals("otro_cliente", repositorio.observarPedidos("otro_cliente").first().single().nombreUsuario)
            repositorio.vaciarCarrito("cliente")
            assertTrue(repositorio.observarCantidadesCarrito("cliente").first().isEmpty())
            assertEquals(1, repositorio.observarPedidos("otro_cliente").first().size)
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun rolesPersistidosImpidenComprasDelAdminYAdministracionDelCliente() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        val baseDatos = abrirBase(nombreBase)
        try {
            val repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
            debeRechazar { repositorio.agregarMedicamento("cliente", medicamentoPrueba()) }
            debeRechazar { repositorio.actualizarMedicamento("cliente", medicamentoPrueba(1).copy(nombre = "Cambio no autorizado")) }
            debeRechazar { repositorio.eliminarMedicamento("cliente", 1) }
            debeRechazar { repositorio.guardarFotoMedicamento("cliente", 1, "content://pruebas/foto.jpg") }
            debeRechazar { repositorio.eliminarFotoMedicamento("cliente", 1) }
            debeRechazar { repositorio.aumentarCantidad("admin", 1) }
            debeRechazar { repositorio.disminuirCantidad("admin", 1) }
            debeRechazar { repositorio.vaciarCarrito("admin") }
            debeRechazar { repositorio.registrarPedido("admin", "Dirección admin") }
            debeRechazar { repositorio.agregarMedicamento("sin_sesion", medicamentoPrueba()) }
            assertEquals("Producto prueba", repositorio.medicamentos.first().single().nombre)
            assertTrue(repositorio.observarCantidadesCarrito("admin").first().isEmpty())
            assertTrue(repositorio.observarPedidos("admin").first().isEmpty())
            assertTrue(repositorio.observarFotosMedicamentos().first().isEmpty())

            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba().copy(nombre = "")) }
            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba().copy(precio = "$0")) }
            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba().copy(precio = "-100")) }
            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba().copy(precio = "texto")) }
            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba().copy(categoria = "No existe")) }
            baseDatos.farmaciaDao().guardarItemCarrito(CartItemEntity("cliente", 1, 999))
            debeRechazar { repositorio.aumentarCantidad("cliente", 1) }
            assertEquals(mapOf(1 to 999), repositorio.observarCantidadesCarrito("cliente").first())
            repositorio.vaciarCarrito("cliente")
            debeRechazar { repositorio.registrarPedido("cliente", "Dirección prueba") }

            // El nombre "admin" no evita la verificación del rol almacenado.
            baseDatos.openHelper.writableDatabase.execSQL("UPDATE users SET role = 'Cliente' WHERE username = 'admin'")
            repositorio.cargarDatosIniciales()
            assertEquals("Cliente", baseDatos.farmaciaDao().buscarUsuario("admin")!!.role)
            debeRechazar { repositorio.agregarMedicamento("admin", medicamentoPrueba()) }
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun registroValidaDuplicadosYSiemprePersisteRolCliente() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        val baseDatos = abrirBase(nombreBase)
        try {
            val repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(emptyList())
            val usuario = repositorio.registrarUsuario(
                " Nuevo_Cliente ", "Nuevo Cliente", "NUEVO@Example.test", "NuevaClave123!"
            ).getOrThrow()
            assertEquals("nuevo_cliente", usuario.nombreUsuario)
            assertEquals("nuevo@example.test", usuario.correo)
            assertEquals(Rol.CLIENTE, usuario.rol)
            val guardado = baseDatos.farmaciaDao().buscarUsuario("nuevo_cliente")!!
            assertEquals("Cliente", guardado.role)
            assertNotEquals("NuevaClave123!", guardado.passwordHash)
            assertTrue(repositorio.registrarUsuario("NUEVO_CLIENTE", "Duplicado", "distinto@example.test", "NuevaClave123!").isFailure)
            assertTrue(repositorio.registrarUsuario("otra_cuenta", "Duplicado", "NUEVO@EXAMPLE.TEST", "NuevaClave123!").isFailure)
            assertTrue(repositorio.registrarUsuario("ab", "Nombre", "valido@example.test", "NuevaClave123!").isFailure)
            assertTrue(repositorio.registrarUsuario("usuario con espacios", "Nombre", "valido@example.test", "NuevaClave123!").isFailure)
            assertTrue(repositorio.registrarUsuario("correo_malo", "Nombre", "a@..test", "NuevaClave123!").isFailure)
            assertTrue(repositorio.registrarUsuario("clave_corta", "Nombre", "valido@example.test", "1234567").isFailure)
            assertTrue(repositorio.registrarUsuario("sin_nombre", "", "valido@example.test", "NuevaClave123!").isFailure)
            debeRechazar {
                baseDatos.farmaciaDao().registrarCliente(UserEntity(
                    username = "admin_falso", passwordHash = guardado.passwordHash, salt = guardado.salt,
                    fullName = "Sin privilegios", email = "falso@example.test", role = "Administrador"
                ))
            }
            // La transacción también evita duplicados cuando dos registros llegan simultáneamente.
            val resultados = coroutineScope {
                listOf(
                    async { repositorio.registrarUsuario("concurrente", "Persona Uno", "uno@example.test", "NuevaClave123!") },
                    async { repositorio.registrarUsuario("concurrente", "Persona Dos", "dos@example.test", "NuevaClave123!") }
                ).map { it.await() }
            }
            assertEquals(1, resultados.count { it.isSuccess })
            assertEquals(1, resultados.count { it.isFailure })
            assertEquals(Rol.CLIENTE, repositorio.autenticarUsuario("NUEVO_CLIENTE", "NuevaClave123!").getOrThrow().rol)
            debeRechazar { repositorio.registrarPedido("nuevo_cliente", "") }
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun fotosPersistenAlReabrirYSeEliminanConElMedicamento() = runBlocking {
        val nombreBase = "test-" + UUID.randomUUID()
        var baseDatos = abrirBase(nombreBase)
        try {
            var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
            val uri = "content://" + contexto.packageName + ".fileprovider/fotos_productos/prueba.jpg"
            repositorio.guardarFotoMedicamento("admin", 1, uri)
            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
            assertEquals(mapOf(1 to uri), repositorio.observarFotosMedicamentos().first())
            assertTrue(runCatching { baseDatos.farmaciaDao().guardarItemCarrito(CartItemEntity("usuario_inexistente", 1, 1)) }.isFailure)
            repositorio.actualizarMedicamento("admin", medicamentoPrueba(1).copy(nombre = "Producto con foto"))
            assertEquals(uri, repositorio.observarFotosMedicamentos().first()[1])
            debeRechazar { repositorio.guardarFotoMedicamento("cliente", 1, "content://otra/foto.jpg") }
            debeRechazar { repositorio.guardarFotoMedicamento("admin", 1, "https://externa/foto.jpg") }
            repositorio.eliminarFotoMedicamento("admin", 1)
            assertTrue(repositorio.observarFotosMedicamentos().first().isEmpty())
            repositorio.guardarFotoMedicamento("admin", 1, uri)
            repositorio.aumentarCantidad("cliente", 1)
            repositorio.eliminarMedicamento("admin", 1)
            assertTrue(repositorio.observarFotosMedicamentos().first().isEmpty())
            assertTrue(repositorio.observarCantidadesCarrito("cliente").first().isEmpty())
            // Las claves foráneas también protegen frente a escrituras directas al DAO.
            assertTrue(runCatching { baseDatos.farmaciaDao().guardarFotoMedicamento(FotoMedicamentoEntity(999, uri)) }.isFailure)
            assertTrue(runCatching { baseDatos.farmaciaDao().guardarItemCarrito(CartItemEntity("cliente", 999, 1)) }.isFailure)
            baseDatos.close()
            baseDatos = abrirBase(nombreBase)
            assertTrue(FarmaciaRepository(baseDatos.farmaciaDao()).observarFotosMedicamentos().first().isEmpty())
        } finally {
            baseDatos.close()
            contexto.deleteDatabase(nombreBase)
        }
    }

    @Test fun migracionesUnoTresYCuatroConservanDatosYCarritoLegadoDelAdmin() = runBlocking {
        for (version in listOf(1, 3, 4)) {
            val nombreBase = "migration-" + UUID.randomUUID()
            crearBaseAnterior(nombreBase, version)
            var baseDatos = abrirBase(nombreBase)
            try {
                var repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
                repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
                assertEquals("Medicamento legado", repositorio.medicamentos.first().single().nombre)
                assertEquals(mapOf(42 to 3), repositorio.observarCantidadesCarrito("admin").first())
                assertTrue(repositorio.observarCantidadesCarrito("cliente").first().isEmpty())
                assertTrue(repositorio.observarCantidadesCarrito("ana_legacy").first().isEmpty())
                assertTrue(repositorio.observarFotosMedicamentos().first().isEmpty())
                assertEquals("true", baseDatos.farmaciaDao().obtenerMetadato("initial_data_seeded"))
                if (version >= 3) {
                    val dao = baseDatos.farmaciaDao()
                    assertEquals("Admin anterior", dao.buscarUsuario("admin")!!.fullName)
                    assertEquals("Dirección conservada", dao.buscarUsuario("admin")!!.direccionEnvio)
                    assertEquals(1, repositorio.observarPedidos("admin").first().size)
                    assertEquals(1, repositorio.observarPedidos("ana_legacy").first().size)
                    assertEquals("Pedido de Ana", repositorio.observarPedidos("ana_legacy").first().single().resumenProductos)
                    assertTrue(repositorio.autenticarUsuario("admin", "Farmacia123!").isSuccess)
                    assertTrue(dao.buscarUsuario("admin")!!.passwordHash.startsWith("pbkdf2_sha1$"))
                }
                // El carrito antiguo se conserva, pero no permite compras desde la cuenta admin.
                debeRechazar { repositorio.registrarPedido("admin", "Dirección conservada") }
                assertEquals(mapOf(42 to 3), repositorio.observarCantidadesCarrito("admin").first())
                repositorio.eliminarMedicamento("admin", 42)
                assertTrue(repositorio.observarCantidadesCarrito("admin").first().isEmpty())
                baseDatos.close()
                baseDatos = abrirBase(nombreBase)
                repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
                repositorio.cargarDatosIniciales(listOf(medicamentoPrueba(1)))
                assertTrue(repositorio.medicamentos.first().isEmpty())
                if (version >= 3) assertEquals(1, repositorio.observarPedidos("ana_legacy").first().size)
            } finally {
                baseDatos.close()
                contexto.deleteDatabase(nombreBase)
            }
        }
    }

    private fun crearBaseAnterior(nombreBase: String, version: Int) {
        val archivo = contexto.getDatabasePath(nombreBase)
        archivo.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { baseDatos ->
            baseDatos.execSQL("CREATE TABLE medicamentos (id INTEGER NOT NULL PRIMARY KEY, nombre TEXT NOT NULL, descripcion TEXT NOT NULL, precio TEXT NOT NULL, calificacion TEXT NOT NULL, enOferta INTEGER NOT NULL, imagenEmoji TEXT NOT NULL, imagenRes INTEGER, categoria TEXT NOT NULL)")
            val referencia = if (version == 4)
                ", FOREIGN KEY(medicamentoId) REFERENCES medicamentos(id) ON UPDATE NO ACTION ON DELETE CASCADE"
            else ""
            baseDatos.execSQL("CREATE TABLE cart_items (medicamentoId INTEGER NOT NULL PRIMARY KEY, quantity INTEGER NOT NULL" + referencia + ")")
            baseDatos.execSQL("INSERT INTO medicamentos VALUES (42, 'Medicamento legado', 'Descripción', '$7.000', '4.8', 1, '', NULL, 'Vitaminas')")
            baseDatos.execSQL("INSERT INTO cart_items VALUES (42, 3)")
            // SQLite directo permite simular una referencia dañada de una versión anterior.
            baseDatos.execSQL("INSERT INTO cart_items VALUES (999, 2)")
            if (version >= 3) {
                baseDatos.execSQL("CREATE TABLE users (username TEXT NOT NULL PRIMARY KEY, passwordHash TEXT NOT NULL, salt TEXT NOT NULL, fullName TEXT NOT NULL, email TEXT NOT NULL, role TEXT NOT NULL, direccionEnvio TEXT NOT NULL)")
                baseDatos.execSQL("CREATE TABLE pedidos (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, username TEXT NOT NULL, fechaFormatted TEXT NOT NULL, totalFormatted TEXT NOT NULL, itemsSummary TEXT NOT NULL, direccionEnvio TEXT NOT NULL)")
                val sal = "bGVnYWN5LXNhbHQ="
                val hashAnterior = MessageDigest.getInstance("SHA-256").digest(("Farmacia123!" + sal).toByteArray()).joinToString("") { "%02x".format(it) }
                baseDatos.execSQL("INSERT INTO users VALUES (?, ?, ?, ?, ?, ?, ?)", arrayOf("admin", hashAnterior, sal, "Admin anterior", "admin@example.test", "Administrador", "Dirección conservada"))
                baseDatos.execSQL("INSERT INTO users VALUES (?, ?, ?, ?, ?, ?, ?)", arrayOf("ana_legacy", hashAnterior, sal, "Ana anterior", "ana@example.test", "Cliente", "Dirección de Ana"))
                baseDatos.execSQL("INSERT INTO pedidos VALUES (1, 'admin', '01/01/2026', '$7.000', 'Pedido conservado', 'Dirección conservada')")
                baseDatos.execSQL("INSERT INTO pedidos VALUES (2, 'ana_legacy', '01/11/2026', '$14.000', 'Pedido de Ana', 'Dirección de Ana')")
            }
            if (version == 4) {
                baseDatos.execSQL("CREATE TABLE app_metadata ('key' TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL)")
                baseDatos.execSQL("INSERT INTO app_metadata ('key', value) VALUES ('initial_data_seeded', 'true')")
            }
            baseDatos.version = version
        }
    }
}
