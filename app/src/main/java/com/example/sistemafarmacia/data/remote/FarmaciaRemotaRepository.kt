package com.example.sistemafarmacia.data.remote

import com.example.sistemafarmacia.model.Categorias
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException

class FarmaciaRemotaRepository(
    val urlBase: String,
    private val cabeceraAutorizacion: String? = null
) {
    // La construcción diferida permite presentar una URL inválida como error recuperable.
    private val api by lazy { ClienteRetrofit.crear(urlBase).create(FarmaciaApi::class.java) }

    suspend fun obtener(): List<MedicamentoRemotoDto> = api.obtenerMedicamentos().filter { medicamento ->
        // El recurso del usuario contiene también registros faker previos a esta app.
        // Se conservan en el servidor y solo se presentan medicamentos completos y válidos.
        medicamento.id.isNotBlank() && medicamento.nombre.isNotBlank() &&
            medicamento.categoria in Categorias.disponibles && medicamento.precio > 0
    }

    suspend fun crear(datos: DatosMedicamentoRemoto): MedicamentoRemotoDto =
        api.crearMedicamento(cabeceraAutorizacion, validar(datos))

    suspend fun editar(id: String, datos: DatosMedicamentoRemoto): MedicamentoRemotoDto {
        require(id.isNotBlank()) { "El medicamento no tiene un identificador remoto válido" }
        return api.editarMedicamento(id, cabeceraAutorizacion, validar(datos))
    }

    suspend fun eliminar(id: String) {
        require(id.isNotBlank()) { "El medicamento no tiene un identificador remoto válido" }
        api.eliminarMedicamento(id, cabeceraAutorizacion)
    }

    private fun validar(datos: DatosMedicamentoRemoto): DatosMedicamentoRemoto {
        require(datos.nombre.isNotBlank()) { "El nombre del medicamento es obligatorio" }
        require(datos.precio in 1..Int.MAX_VALUE.toLong()) { "Ingresa un precio entero positivo dentro del rango permitido" }
        require(datos.categoria in Categorias.disponibles) { "Selecciona una categoría válida" }
        return datos.copy(nombre = datos.nombre.trim(), descripcion = datos.descripcion.trim())
    }
}

/** Traduce fallos de transporte y HTTP sin mostrar credenciales ni detalles internos. */
fun mensajeErrorRemoto(error: Exception): String = when (error) {
    is HttpException -> {
        val mensajeServidor = runCatching {
            val json = JsonParser.parseString(error.response()?.errorBody()?.string().orEmpty())
            if (json.isJsonObject) json.asJsonObject.get("mensaje")?.asString else null
        }.getOrNull()
        mensajeServidor ?: when (error.code()) {
            400, 422 -> "Revisa los datos del medicamento e inténtalo de nuevo"
            401 -> "La API rechazó las credenciales. Revisa la cuenta y la configuración"
            403 -> "La API permite esta operación únicamente a administradores"
            404 -> "No se encontró el recurso. Revisa la dirección de la API"
            429 -> "El servicio recibió demasiadas consultas. Inténtalo más tarde"
            in 500..599 -> "El servicio no está disponible temporalmente. Inténtalo de nuevo"
            else -> "La API respondió con un error (${error.code()})"
        }
    }
    is IOException -> "No se pudo conectar. Revisa Internet y la dirección de la API y vuelve a intentar"
    is IllegalArgumentException -> error.message ?: "Revisa la dirección de la API y los datos ingresados"
    else -> "No fue posible procesar la respuesta del servicio. Inténtalo de nuevo"
}
