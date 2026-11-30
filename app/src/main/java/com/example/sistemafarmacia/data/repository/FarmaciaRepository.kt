package com.example.sistemafarmacia.data.repository

import com.example.sistemafarmacia.data.DatosIniciales
import com.example.sistemafarmacia.data.local.FarmaciaDao
import com.example.sistemafarmacia.data.local.FotoMedicamentoEntity
import com.example.sistemafarmacia.data.local.MedicamentoEntity
import com.example.sistemafarmacia.data.local.PedidoEntity
import com.example.sistemafarmacia.data.local.UserEntity
import com.example.sistemafarmacia.model.Categorias
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.model.Pedido
import com.example.sistemafarmacia.model.Rol
import com.example.sistemafarmacia.model.Usuario
import com.example.sistemafarmacia.util.SeguridadContrasenas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FarmaciaRepository(private val dao: FarmaciaDao) {
    val medicamentos: Flow<List<Medicamento>> = dao.observarMedicamentos().map { lista ->
        lista.map { it.aModelo() }
    }

    fun observarCantidadesCarrito(nombreUsuario: String): Flow<Map<Int, Int>> = dao.observarCarrito(nombreUsuario).map { items ->
        items.associate { it.medicamentoId to it.quantity }
    }

    fun observarFotosMedicamentos(): Flow<Map<Int, String>> = dao.observarFotosMedicamentos().map { fotos ->
        fotos.associate { it.medicamentoId to it.uri }
    }

    fun observarPedidos(nombreUsuario: String): Flow<List<Pedido>> {
        return dao.observarPedidosUsuario(nombreUsuario).map { lista -> lista.map { it.aModelo() } }
    }

    suspend fun cargarDatosIniciales(medicamentosIniciales: List<Medicamento> = DatosIniciales.medicamentos) = withContext(Dispatchers.IO) {
        dao.cargarMedicamentosIniciales(medicamentosIniciales.map { it.aEntidad() })
        crearUsuarioDemoSiFalta("admin", "Farmacia123!", "Administrador GestorPharma", "admin@gestorpharma.com", Rol.ADMINISTRADOR)
        crearUsuarioDemoSiFalta("cliente", "Cliente123!", "Cliente de demostración", "cliente@gestorpharma.com", Rol.CLIENTE)
    }

    private suspend fun crearUsuarioDemoSiFalta(nombreUsuario: String, contrasena: String, nombre: String, correo: String, rol: Rol) {
        if (dao.buscarUsuario(nombreUsuario) == null) {
            val sal = SeguridadContrasenas.generarSal()
            val hash = SeguridadContrasenas.calcularHash(contrasena, sal)
            dao.insertarUsuario(
                UserEntity(
                    username = nombreUsuario,
                    passwordHash = hash,
                    salt = sal,
                    fullName = nombre,
                    email = correo,
                    role = rol.nombre,
                    direccionEnvio = "Calle 12 # 34 - 56, Barrio Centro"
                )
            )
        }
    }

    suspend fun autenticarUsuario(nombreUsuario: String, contrasena: String): Result<Usuario> = withContext(Dispatchers.IO) {
        val nombre = nombreUsuario.trim()
        if (nombre.isEmpty() || contrasena.isEmpty()) {
            return@withContext Result.failure(Exception("Por favor ingresa el usuario y la contraseña"))
        }
        val usuario = dao.buscarUsuario(nombre) ?: dao.buscarUsuario(nombre.lowercase(Locale.ROOT))
            ?: return@withContext Result.failure(Exception("Usuario o contraseña incorrectos"))

        if (!SeguridadContrasenas.verificarContrasena(contrasena, usuario.salt, usuario.passwordHash)) {
            return@withContext Result.failure(Exception("Usuario o contraseña incorrectos"))
        }
        if (SeguridadContrasenas.necesitaActualizar(usuario.passwordHash)) {
            val sal = SeguridadContrasenas.generarSal()
            dao.actualizarClave(usuario.username, SeguridadContrasenas.calcularHash(contrasena, sal), sal)
        }
        Result.success(
            Usuario(
                nombreUsuario = usuario.username,
                nombreCompleto = usuario.fullName,
                correo = usuario.email,
                rol = Rol.desdeNombreGuardado(usuario.role),
                direccionEnvio = usuario.direccionEnvio
            )
        )
    }

    suspend fun actualizarDireccionEnvio(nombreUsuario: String, nuevaDireccion: String) {
        requireNotNull(dao.buscarUsuario(nombreUsuario)) { "Inicia sesión para actualizar tu perfil" }
        require(nuevaDireccion.isNotBlank()) { "La dirección de envío es obligatoria" }
        require(nuevaDireccion.trim().length <= 250) { "La dirección admite hasta 250 caracteres" }
        dao.actualizarDireccionEnvio(nombreUsuario, nuevaDireccion.trim())
    }

    suspend fun registrarUsuario(
        nombreUsuario: String,
        nombreCompleto: String,
        correo: String,
        contrasena: String
    ): Result<Usuario> = withContext(Dispatchers.IO) {
        try {
            val usuarioNombre = nombreUsuario.trim().lowercase(Locale.ROOT)
            val usuarioCorreo = correo.trim().lowercase(Locale.ROOT)
            val nombre = nombreCompleto.trim()
            require(usuarioNombre.isNotEmpty() && nombre.isNotEmpty() && usuarioCorreo.isNotEmpty() && contrasena.isNotBlank()) {
                "Por favor completa todos los campos"
            }
            require(usuarioNombre.matches(Regex("[a-z0-9._-]{3,30}"))) {
                "El usuario debe tener entre 3 y 30 letras, números, puntos, guiones o guiones bajos"
            }
            require(nombre.length in 2..100) { "El nombre debe tener entre 2 y 100 caracteres" }
            require(usuarioCorreo.length <= 254 && usuarioCorreo.matches(Regex(
                "[a-z0-9._%+-]+@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}"
            ))) { "Ingresa un correo válido" }
            require(contrasena.length in 8..128) { "La contraseña debe tener entre 8 y 128 caracteres" }
            // Las comprobaciones rápidas evitan calcular un hash si ya existe la cuenta.
            require(dao.buscarUsuarioSinMayusculas(usuarioNombre) == null) { "El usuario ya existe" }
            require(dao.buscarPorCorreo(usuarioCorreo) == null) { "El correo ya está registrado" }
            val sal = SeguridadContrasenas.generarSal()
            val hash = SeguridadContrasenas.calcularHash(contrasena, sal)
            dao.registrarCliente(UserEntity(
                username = usuarioNombre, passwordHash = hash, salt = sal,
                fullName = nombre, email = usuarioCorreo, role = Rol.CLIENTE.nombre,
                direccionEnvio = ""
            ))
            Result.success(Usuario(
                nombreUsuario = usuarioNombre, nombreCompleto = nombre,
                correo = usuarioCorreo, rol = Rol.CLIENTE, direccionEnvio = ""
            ))
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun registrarPedido(nombreUsuario: String, direccionEnvio: String) {
        verificarCliente(nombreUsuario)
        require(direccionEnvio.isNotBlank()) { "Completa tu dirección de envío en Perfil antes de confirmar el pedido" }
        require(direccionEnvio.trim().length <= 250) { "La dirección admite hasta 250 caracteres" }
        val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        dao.confirmarPedido(nombreUsuario, fecha, direccionEnvio)
    }

    suspend fun agregarMedicamento(nombreUsuario: String, medicamento: Medicamento) {
        verificarAdministrador(nombreUsuario)
        dao.insertarNuevoMedicamento(validarMedicamento(medicamento).aEntidad())
    }

    suspend fun actualizarMedicamento(nombreUsuario: String, medicamento: Medicamento) {
        verificarAdministrador(nombreUsuario)
        val medicamentoValidado = validarMedicamento(medicamento)
        requireNotNull(dao.buscarMedicamento(medicamentoValidado.id)) { "El medicamento ya no está disponible" }
        dao.actualizarMedicamento(medicamentoValidado.aEntidad())
    }

    suspend fun eliminarMedicamento(nombreUsuario: String, medicamentoId: Int) {
        verificarAdministrador(nombreUsuario)
        dao.eliminarMedicamento(medicamentoId)
    }

    suspend fun vaciarCarrito(nombreUsuario: String) {
        verificarCliente(nombreUsuario)
        dao.vaciarCarrito(nombreUsuario)
    }

    suspend fun aumentarCantidad(nombreUsuario: String, medicamentoId: Int) {
        verificarCliente(nombreUsuario)
        dao.aumentarCantidadCarrito(nombreUsuario, medicamentoId)
    }

    suspend fun disminuirCantidad(nombreUsuario: String, medicamentoId: Int) {
        verificarCliente(nombreUsuario)
        dao.disminuirCantidadCarrito(nombreUsuario, medicamentoId)
    }

    suspend fun verificarAdministrador(nombreUsuario: String) {
        val usuario = dao.buscarUsuario(nombreUsuario)
        check(usuario != null && Rol.desdeNombreGuardado(usuario.role) == Rol.ADMINISTRADOR) {
            "Esta acción requiere una cuenta de administrador"
        }
    }

    suspend fun verificarCliente(nombreUsuario: String) {
        val usuario = dao.buscarUsuario(nombreUsuario)
        check(usuario != null && Rol.desdeNombreGuardado(usuario.role) == Rol.CLIENTE) {
            "Inicia sesión con una cuenta de cliente para realizar compras"
        }
    }

    suspend fun guardarFotoMedicamento(nombreUsuario: String, medicamentoId: Int, uri: String) {
        verificarAdministrador(nombreUsuario)
        requireNotNull(dao.buscarMedicamento(medicamentoId)) { "El medicamento ya no está disponible" }
        val fotoUri = uri.trim()
        require(fotoUri.startsWith("content://") || fotoUri.startsWith("file://")) { "La foto debe pertenecer al almacenamiento del dispositivo" }
        require(fotoUri.length <= 2048 && fotoUri.none { it.isISOControl() }) { "La dirección de la foto no es válida" }
        dao.guardarFotoMedicamento(FotoMedicamentoEntity(medicamentoId, fotoUri))
    }

    suspend fun eliminarFotoMedicamento(nombreUsuario: String, medicamentoId: Int) {
        verificarAdministrador(nombreUsuario)
        dao.eliminarFotoMedicamento(medicamentoId)
    }
}

private fun validarMedicamento(medicamento: Medicamento): Medicamento {
    require(medicamento.nombre.isNotBlank()) { "El nombre del producto es obligatorio" }
    require(medicamento.categoria in Categorias.disponibles) { "Selecciona una categoría válida" }
    val precio = medicamento.precio.trim().removePrefix("$")
    require(precio.matches(Regex("(?:[0-9]+|[0-9]{1,3}(?:\\.[0-9]{3})+)"))) {
        "El precio debe ser un número entero positivo"
    }
    val precioNumerico = precio.replace(".", "").toIntOrNull()
    require(precioNumerico != null && precioNumerico > 0) { "El precio debe ser un número entero positivo dentro del rango permitido" }
    return medicamento.copy(nombre = medicamento.nombre.trim(), descripcion = medicamento.descripcion.trim())
}

private fun MedicamentoEntity.aModelo() = Medicamento(
    id = id,
    nombre = nombre,
    descripcion = descripcion,
    precio = precio,
    calificacion = calificacion,
    enOferta = enOferta,
    imagenEmoji = imagenEmoji,
    imagenRes = imagenRes,
    categoria = categoria
)

private fun Medicamento.aEntidad() = MedicamentoEntity(
    id = id,
    nombre = nombre,
    descripcion = descripcion,
    precio = precio,
    calificacion = calificacion,
    enOferta = enOferta,
    imagenEmoji = imagenEmoji,
    imagenRes = imagenRes,
    categoria = categoria
)

private fun PedidoEntity.aModelo() = Pedido(
    id = id,
    nombreUsuario = username,
    fecha = fechaFormatted,
    total = totalFormatted,
    resumenProductos = itemsSummary,
    direccionEnvio = direccionEnvio
)
