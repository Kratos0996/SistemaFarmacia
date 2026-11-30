package com.example.sistemafarmacia.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sistemafarmacia.data.repository.FarmaciaRepository
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.model.Pedido
import com.example.sistemafarmacia.model.Rol
import com.example.sistemafarmacia.model.Usuario
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FarmaciaViewModel(private val repositorio: FarmaciaRepository) : ViewModel() {
    var claveSesion = UUID.randomUUID().toString()
        private set
    private var tareaInicializacion: Job? = null
    private var errorInicializacion: Exception? = null
    private var tareaAcceso: Job? = null
    private var tareaDatosUsuario: Job? = null
    private var importando = false

    private val _usuarioActual = MutableStateFlow<Usuario?>(null)
    val usuarioActual = _usuarioActual.asStateFlow()
    private val _autenticando = MutableStateFlow(false)
    val autenticando = _autenticando.asStateFlow()
    private val _registrando = MutableStateFlow(false)
    val registrando = _registrando.asStateFlow()
    private val _mostrarRegistro = MutableStateFlow(false)
    val mostrarRegistro = _mostrarRegistro.asStateFlow()
    private val _errorAcceso = MutableStateFlow<String?>(null)
    val errorAcceso = _errorAcceso.asStateFlow()
    private val _errorOperacion = MutableStateFlow<String?>(null)
    val errorOperacion = _errorOperacion.asStateFlow()
    private val _guardandoPedido = MutableStateFlow(false)
    val guardandoPedido = _guardandoPedido.asStateFlow()
    private val _busqueda = MutableStateFlow("")
    val busqueda = _busqueda.asStateFlow()
    private val _categoriaSeleccionada = MutableStateFlow<String?>(null)
    val categoriaSeleccionada = _categoriaSeleccionada.asStateFlow()

    private val _cantidadesCarrito = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val cantidadesCarrito = _cantidadesCarrito.asStateFlow()
    private val _historialPedidos = MutableStateFlow<List<Pedido>>(emptyList())
    val historialPedidos = _historialPedidos.asStateFlow()

    val listaMedicamentos = combine(
        repositorio.medicamentos, repositorio.observarFotosMedicamentos()
    ) { medicamentos, fotos ->
        medicamentos.map { it.copy(fotoUri = fotos[it.id]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val medicamentosFiltrados = combine(
        listaMedicamentos, _busqueda, _categoriaSeleccionada
    ) { medicamentos, texto, categoria ->
        medicamentos.filter { medicamento ->
            val coincideTexto = medicamento.nombre.contains(texto, ignoreCase = true) ||
                medicamento.descripcion.contains(texto, ignoreCase = true)
            val coincideCategoria = categoria == null || medicamento.categoria == categoria
            coincideTexto && coincideCategoria
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        tareaInicializacion = viewModelScope.launch {
            try {
                repositorio.cargarDatosIniciales()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                errorInicializacion = error
                _errorAcceso.value = "No se pudo abrir la base de datos. Vuelve a abrir la aplicación."
            }
        }
    }

    fun iniciarSesion(nombreUsuario: String, contrasena: String) {
        if (_autenticando.value || _registrando.value) return
        if (nombreUsuario.isBlank() || contrasena.isEmpty()) {
            _errorAcceso.value = "Por favor ingresa el usuario y la contraseña"
            return
        }
        _autenticando.value = true
        _errorAcceso.value = null
        tareaAcceso = viewModelScope.launch {
            try {
                esperarDatosIniciales()
                repositorio.autenticarUsuario(nombreUsuario, contrasena)
                    .onSuccess { abrirSesion(it) }
                    .onFailure { _errorAcceso.value = it.message ?: "No se pudo iniciar sesión" }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _errorAcceso.value = error.message ?: "No se pudo iniciar sesión"
            } finally {
                _autenticando.value = false
            }
        }
    }

    private suspend fun esperarDatosIniciales() {
        tareaInicializacion?.join()
        check(errorInicializacion == null) { "No se pudo abrir la base de datos. Vuelve a abrir la aplicación." }
    }

    private fun abrirSesion(usuario: Usuario) {
        tareaDatosUsuario?.cancel()
        // Se limpian antes de publicar el nuevo usuario para no mostrar datos de otra cuenta.
        _cantidadesCarrito.value = emptyMap()
        _historialPedidos.value = emptyList()
        _errorOperacion.value = null
        _busqueda.value = ""
        _categoriaSeleccionada.value = null
        claveSesion = UUID.randomUUID().toString()
        _usuarioActual.value = usuario
        _mostrarRegistro.value = false
        if (usuario.rol != Rol.CLIENTE) return
        tareaDatosUsuario = viewModelScope.launch {
            coroutineScope {
                launch {
                    repositorio.observarCantidadesCarrito(usuario.nombreUsuario).collect { cantidades ->
                        if (_usuarioActual.value?.nombreUsuario == usuario.nombreUsuario) {
                            _cantidadesCarrito.value = cantidades
                        }
                    }
                }
                launch {
                    repositorio.observarPedidos(usuario.nombreUsuario).collect { pedidos ->
                        if (_usuarioActual.value?.nombreUsuario == usuario.nombreUsuario) {
                            _historialPedidos.value = pedidos
                        }
                    }
                }
            }
        }
    }

    fun cerrarSesion() {
        tareaAcceso?.cancel()
        tareaDatosUsuario?.cancel()
        _usuarioActual.value = null
        _cantidadesCarrito.value = emptyMap()
        _historialPedidos.value = emptyList()
        _busqueda.value = ""
        _categoriaSeleccionada.value = null
        _errorAcceso.value = null
        _errorOperacion.value = null
        _mostrarRegistro.value = false
    }

    fun mostrarPantallaRegistro(mostrar: Boolean) {
        if (_autenticando.value || _registrando.value) return
        _mostrarRegistro.value = mostrar
        _errorAcceso.value = null
    }

    fun registrarUsuario(nombreUsuario: String, nombreCompleto: String, correo: String, contrasena: String) {
        if (_registrando.value || _autenticando.value) return
        _registrando.value = true
        _errorAcceso.value = null
        tareaAcceso = viewModelScope.launch {
            try {
                esperarDatosIniciales()
                repositorio.registrarUsuario(nombreUsuario, nombreCompleto, correo, contrasena)
                    .onSuccess { abrirSesion(it) }
                    .onFailure { _errorAcceso.value = it.message ?: "No se pudo crear la cuenta" }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _errorAcceso.value = error.message ?: "No se pudo crear la cuenta"
            } finally {
                _registrando.value = false
            }
        }
    }

    fun limpiarErrorOperacion() { _errorOperacion.value = null }
    fun cambiarBusqueda(texto: String) { _busqueda.value = texto }
    fun seleccionarCategoria(categoria: String) {
        _categoriaSeleccionada.value = if (_categoriaSeleccionada.value == categoria) null else categoria
    }

    fun actualizarDireccionEnvio(direccion: String) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion {
            repositorio.actualizarDireccionEnvio(usuario.nombreUsuario, direccion)
            if (_usuarioActual.value?.nombreUsuario == usuario.nombreUsuario) {
                _usuarioActual.value = usuario.copy(direccionEnvio = direccion.trim())
            }
        }
    }

    fun aumentarCantidad(id: Int) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.aumentarCantidad(usuario.nombreUsuario, id) }
    }
    fun disminuirCantidad(id: Int) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.disminuirCantidad(usuario.nombreUsuario, id) }
    }
    fun vaciarCarrito() {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.vaciarCarrito(usuario.nombreUsuario) }
    }
    fun agregarMedicamento(medicamento: Medicamento) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.agregarMedicamento(usuario.nombreUsuario, medicamento) }
    }
    fun actualizarMedicamento(medicamento: Medicamento) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.actualizarMedicamento(usuario.nombreUsuario, medicamento) }
    }
    fun eliminarMedicamento(id: Int) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.eliminarMedicamento(usuario.nombreUsuario, id) }
    }
    fun guardarFotoMedicamento(id: Int, uri: String) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.guardarFotoMedicamento(usuario.nombreUsuario, id, uri) }
    }

    fun guardarEnInventario(medicamento: Medicamento, alGuardar: () -> Unit) {
        val usuario = _usuarioActual.value ?: return
        if (importando) return
        importando = true
        val sesion = claveSesion
        viewModelScope.launch {
            try {
                val anterior = repositorio.medicamentos.first().find { it.nombre.equals(medicamento.nombre, ignoreCase = true) }
                if (anterior == null) {
                    repositorio.agregarMedicamento(usuario.nombreUsuario, medicamento.copy(id = 0))
                } else {
                    repositorio.actualizarMedicamento(usuario.nombreUsuario, anterior.copy(
                        descripcion = medicamento.descripcion, precio = medicamento.precio,
                        categoria = medicamento.categoria, enOferta = medicamento.enOferta
                    ))
                }
                if (claveSesion == sesion && _usuarioActual.value != null) alGuardar()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                if (claveSesion == sesion) _errorOperacion.value = error.message ?: "No se pudo guardar el producto en inventario"
            } finally {
                importando = false
            }
        }
    }
    fun eliminarFotoMedicamento(id: Int) {
        val usuario = _usuarioActual.value ?: return
        ejecutarOperacion { repositorio.eliminarFotoMedicamento(usuario.nombreUsuario, id) }
    }

    fun registrarPedido(alGuardar: () -> Unit) {
        val usuario = _usuarioActual.value ?: return
        if (_guardandoPedido.value) return
        val sesion = claveSesion
        _guardandoPedido.value = true
        viewModelScope.launch {
            try {
                repositorio.registrarPedido(usuario.nombreUsuario, usuario.direccionEnvio)
                if (claveSesion == sesion && _usuarioActual.value != null) alGuardar()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                if (claveSesion == sesion) _errorOperacion.value = error.message ?: "No se pudo guardar el pedido"
            } finally {
                _guardandoPedido.value = false
            }
        }
    }

    private fun ejecutarOperacion(operacion: suspend () -> Unit) {
        if (_usuarioActual.value == null) return
        val sesion = claveSesion
        viewModelScope.launch {
            try {
                operacion()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                if (claveSesion == sesion && _usuarioActual.value != null) {
                    _errorOperacion.value = error.message ?: "No se pudo completar la operación"
                }
            }
        }
    }
}

class FarmaciaViewModelFactory(private val repositorio: FarmaciaRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FarmaciaViewModel::class.java))
        return FarmaciaViewModel(repositorio) as T
    }
}
