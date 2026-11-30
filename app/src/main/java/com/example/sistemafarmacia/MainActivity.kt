package com.example.sistemafarmacia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.sistemafarmacia.data.local.FarmaciaDatabase
import com.example.sistemafarmacia.data.remote.FarmaciaRemotaRepository
import com.example.sistemafarmacia.data.remote.TasaCambioRepository
import com.example.sistemafarmacia.data.repository.FarmaciaRepository
import com.example.sistemafarmacia.model.Categoria
import com.example.sistemafarmacia.model.Categorias
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.model.Rol
import com.example.sistemafarmacia.model.Rutas
import com.example.sistemafarmacia.ui.screens.*
import com.example.sistemafarmacia.ui.theme.SistemaFarmaciaTheme
import com.example.sistemafarmacia.viewmodel.*
import java.util.Locale
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val baseDatos = FarmaciaDatabase.obtenerInstancia(applicationContext)
        val repositorio = FarmaciaRepository(baseDatos.farmaciaDao())
        val fabrica = FarmaciaViewModelFactory(repositorio)
        setContent {
            SistemaFarmaciaTheme {
                val farmaciaViewModel: FarmaciaViewModel = viewModel(factory = fabrica)
                AppFarmacia(farmaciaViewModel)
            }
        }
    }
}

@Composable
fun AppFarmacia(viewModel: FarmaciaViewModel) {
    val usuarioActual by viewModel.usuarioActual.collectAsStateWithLifecycle()
    val autenticando by viewModel.autenticando.collectAsStateWithLifecycle()
    val errorAcceso by viewModel.errorAcceso.collectAsStateWithLifecycle()
    val registrando by viewModel.registrando.collectAsStateWithLifecycle()
    val mostrarRegistro by viewModel.mostrarRegistro.collectAsStateWithLifecycle()

    if (usuarioActual == null) {
        Scaffold { espacio ->
            Box(Modifier.padding(espacio)) {
                if (mostrarRegistro) {
                    RegistroScreen(
                        autenticando = registrando,
                        mensajeError = errorAcceso,
                        alRegistrarse = { usuario, nombre, correo, contrasena ->
                            viewModel.registrarUsuario(usuario, nombre, correo, contrasena)
                        },
                        alIrLogin = { viewModel.mostrarPantallaRegistro(false) }
                    )
                } else {
                    InicioSesionScreen(
                        autenticando = autenticando,
                        mensajeError = errorAcceso,
                        alIniciarSesion = { usuario, contrasena -> viewModel.iniciarSesion(usuario, contrasena) },
                        alIrRegistro = { viewModel.mostrarPantallaRegistro(true) }
                    )
                }
            }
        }
    } else {
        // La navegación anterior se descarta al cerrar o cambiar de cuenta.
        key(viewModel.claveSesion) { ContenidoFarmacia(viewModel) }
    }
}

private data class Destino(val ruta: String, val nombre: String, val icono: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContenidoFarmacia(viewModel: FarmaciaViewModel) {
    val usuarioActual by viewModel.usuarioActual.collectAsStateWithLifecycle()
    val usuario = usuarioActual ?: return
    val administrador = usuario.rol == Rol.ADMINISTRADOR
    val busqueda by viewModel.busqueda.collectAsStateWithLifecycle()
    val categoriaSeleccionada by viewModel.categoriaSeleccionada.collectAsStateWithLifecycle()
    val cantidadesCarrito by viewModel.cantidadesCarrito.collectAsStateWithLifecycle()
    val medicamentos by viewModel.listaMedicamentos.collectAsStateWithLifecycle()
    val medicamentosFiltrados by viewModel.medicamentosFiltrados.collectAsStateWithLifecycle()
    val historialPedidos by viewModel.historialPedidos.collectAsStateWithLifecycle()
    val errorOperacion by viewModel.errorOperacion.collectAsStateWithLifecycle()
    val avisos = remember { SnackbarHostState() }
    val alcance = rememberCoroutineScope()
    val navegacion = rememberNavController()
    val entradaActual by navegacion.currentBackStackEntryAsState()
    val rutaActual = entradaActual?.destination?.route ?: Rutas.INICIO
    val contexto = LocalContext.current.applicationContext

    LaunchedEffect(errorOperacion) {
        errorOperacion?.let { mensaje ->
            avisos.showSnackbar(mensaje)
            viewModel.limpiarErrorOperacion()
        }
    }

    val categorias = Categorias.disponibles.map { Categoria(it) }
    val cantidadCarrito = cantidadesCarrito.values.sum()
    val total = medicamentos.sumOf { medicamento ->
        val cantidad = cantidadesCarrito[medicamento.id] ?: 0
        val precio = medicamento.precio.filter(Char::isDigit).toLongOrNull() ?: 0L
        cantidad * precio
    }
    val totalFormateado = "$" + String.format(Locale.US, "%,d", total).replace(',', '.')
    val destinos = if (administrador) listOf(
        Destino(Rutas.INICIO, "Inicio", Icons.Default.Home),
        Destino(Rutas.INVENTARIO, "Inventario", Icons.Default.Inventory2),
        Destino(Rutas.REMOTO, "En línea", Icons.Default.Cloud),
        Destino(Rutas.PERFIL, "Perfil", Icons.Default.Person)
    ) else listOf(
        Destino(Rutas.INICIO, "Catálogo", Icons.Default.Home),
        Destino(Rutas.CARRITO, "Carrito", Icons.Default.ShoppingCart),
        Destino(Rutas.PRECIOS, "Precios", Icons.Default.CurrencyExchange),
        Destino(Rutas.PERFIL, "Perfil", Icons.Default.Person)
    )
    val irA: (String) -> Unit = { ruta ->
        navegacion.navigate(ruta) {
            popUpTo(Rutas.INICIO) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = { Text("GestorPharma", fontWeight = FontWeight.Bold) })
                if (!administrador && rutaActual == Rutas.INICIO) {
                    OutlinedTextField(
                        value = busqueda,
                        onValueChange = { viewModel.cambiarBusqueda(it) },
                        placeholder = { Text("Buscar medicamento...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (busqueda.isNotEmpty()) {
                                IconButton(onClick = { viewModel.cambiarBusqueda("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                destinos.forEach { destino ->
                    NavigationBarItem(
                        selected = rutaActual == destino.ruta,
                        onClick = { irA(destino.ruta) },
                        icon = {
                            BadgedBox(badge = {
                                if (destino.ruta == Rutas.CARRITO && cantidadCarrito > 0) {
                                    Badge { Text(if (cantidadCarrito > 99) "99+" else cantidadCarrito.toString()) }
                                }
                            }) { Icon(destino.icono, contentDescription = null) }
                        },
                        label = { Text(destino.nombre) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(avisos) }
    ) { espacio ->
        NavHost(navegacion, startDestination = Rutas.INICIO, modifier = Modifier.padding(espacio)) {
            composable(Rutas.INICIO) {
                if (administrador) {
                    InicioAdminScreen(
                        usuarioActual = usuario,
                        totalProductos = medicamentos.size,
                        alIrInventario = { irA(Rutas.INVENTARIO) },
                        alIrDatosRemotos = { irA(Rutas.REMOTO) }
                    )
                } else {
                    InicioClienteScreen(
                        usuarioActual = usuario,
                        listaCategorias = categorias,
                        categoriaSeleccionada = categoriaSeleccionada,
                        alSeleccionarCategoria = { viewModel.seleccionarCategoria(it) },
                        medicamentosFiltrados = medicamentosFiltrados,
                        cantidadesCarrito = cantidadesCarrito,
                        alAumentar = { viewModel.aumentarCantidad(it) },
                        alDisminuir = { viewModel.disminuirCantidad(it) }
                    )
                }
            }
            if (administrador) {
                composable(Rutas.INVENTARIO) {
                    GestionInventarioScreen(
                        listaMedicamentos = medicamentos,
                        alAgregarMedicamento = { viewModel.agregarMedicamento(it) },
                        alActualizarMedicamento = { viewModel.actualizarMedicamento(it) },
                        alEliminarMedicamento = { viewModel.eliminarMedicamento(it) },
                        alGuardarFoto = { id, uri -> viewModel.guardarFotoMedicamento(id, uri) },
                        alEliminarFoto = { viewModel.eliminarFotoMedicamento(it) }
                    )
                }
                composable(Rutas.REMOTO) {
                    val fabrica = remember { FarmaciaRemotaViewModelFactory(FarmaciaRemotaRepository(BuildConfig.URL_CATALOGO), true) }
                    val remoto: FarmaciaRemotaViewModel = viewModel(factory = fabrica)
                    val estado by remoto.estado.collectAsStateWithLifecycle()
                    CatalogoRemotoScreen(
                        estado = estado,
                        alReintentar = { remoto.cargar() },
                        alCrear = { remoto.crear(it) },
                        alEditar = { id, datos -> remoto.editar(id, datos) },
                        alEliminar = { remoto.eliminar(it) },
                        alLimpiarMensaje = { remoto.limpiarMensaje() },
                        alGuardarEnInventario = { producto ->
                            val precio = "$" + String.format(Locale.US, "%,d", producto.precio).replace(',', '.')
                            viewModel.guardarEnInventario(
                                Medicamento(0, producto.nombre, producto.descripcion, precio, enOferta = producto.enOferta, categoria = producto.categoria)
                            ) { alcance.launch { avisos.showSnackbar("Producto guardado en el inventario") } }
                        }
                    )
                }
            } else {
                composable(Rutas.CARRITO) {
                    CarritoScreen(
                        cantidadesCarrito = cantidadesCarrito,
                        listaMedicamentos = medicamentos,
                        totalFormateado = totalFormateado,
                        direccionEnvio = usuario.direccionEnvio,
                        alAumentar = { viewModel.aumentarCantidad(it) },
                        alDisminuir = { viewModel.disminuirCantidad(it) },
                        alVaciarCarrito = { viewModel.vaciarCarrito() },
                        alConfirmarPedido = {
                            viewModel.registrarPedido { alcance.launch { avisos.showSnackbar("Pedido registrado") } }
                        }
                    )
                }
                composable(Rutas.PRECIOS) {
                    val fabrica = remember { TasaCambioViewModelFactory(TasaCambioRepository(contexto)) }
                    val cambio: TasaCambioViewModel = viewModel(factory = fabrica)
                    val estado by cambio.estado.collectAsStateWithLifecycle()
                    PreciosScreen(estado, medicamentos, alReintentar = { cambio.cargar() })
                }
            }
            composable(Rutas.PERFIL) {
                PerfilScreen(
                    usuarioActual = usuario,
                    historialPedidos = historialPedidos,
                    alActualizarDireccion = { viewModel.actualizarDireccionEnvio(it) },
                    alCerrarSesion = { viewModel.cerrarSesion() }
                )
            }
        }
    }
}
