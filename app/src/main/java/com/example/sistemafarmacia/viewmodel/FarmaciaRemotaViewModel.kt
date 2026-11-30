package com.example.sistemafarmacia.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sistemafarmacia.data.remote.DatosMedicamentoRemoto
import com.example.sistemafarmacia.data.remote.FarmaciaRemotaRepository
import com.example.sistemafarmacia.data.remote.MedicamentoRemotoDto
import com.example.sistemafarmacia.data.remote.mensajeErrorRemoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadoFarmaciaRemota(
    val medicamentos: List<MedicamentoRemotoDto> = emptyList(),
    val cargando: Boolean = false,
    val guardando: Boolean = false,
    val error: String? = null,
    val mensaje: String? = null
)

class FarmaciaRemotaViewModel(
    private val repositorio: FarmaciaRemotaRepository,
    val esAdministrador: Boolean
) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoFarmaciaRemota())
    val estado = _estado.asStateFlow()
    private var tarea: Job? = null

    init { cargar() }

    fun cargar() = ejecutar(esCambio = false) {
        _estado.value = _estado.value.copy(medicamentos = repositorio.obtener())
    }

    fun crear(datos: DatosMedicamentoRemoto) {
        if (!puedeModificar()) return
        ejecutar(esCambio = true) {
            val creado = repositorio.crear(datos)
            _estado.value = _estado.value.copy(
                medicamentos = _estado.value.medicamentos + creado,
                mensaje = "Medicamento registrado en la API"
            )
        }
    }

    fun editar(id: String, datos: DatosMedicamentoRemoto) {
        if (!puedeModificar()) return
        ejecutar(esCambio = true) {
            val actualizado = repositorio.editar(id, datos)
            _estado.value = _estado.value.copy(
                medicamentos = _estado.value.medicamentos.map { if (it.id == id) actualizado else it },
                mensaje = "Medicamento actualizado en la API"
            )
        }
    }

    fun eliminar(id: String) {
        if (!puedeModificar()) return
        ejecutar(esCambio = true) {
            repositorio.eliminar(id)
            _estado.value = _estado.value.copy(
                medicamentos = _estado.value.medicamentos.filterNot { it.id == id },
                mensaje = "Medicamento eliminado de la API"
            )
        }
    }

    fun limpiarMensaje() { _estado.value = _estado.value.copy(mensaje = null) }

    private fun puedeModificar(): Boolean {
        if (!esAdministrador) _estado.value = _estado.value.copy(error = "Esta acción requiere una cuenta administradora")
        return esAdministrador
    }

    private fun ejecutar(esCambio: Boolean, accion: suspend () -> Unit) {
        if (tarea?.isActive == true) return
        _estado.value = _estado.value.copy(cargando = !esCambio, guardando = esCambio, error = null, mensaje = null)
        tarea = viewModelScope.launch {
            try {
                accion()
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                _estado.value = _estado.value.copy(error = mensajeErrorRemoto(error))
            } finally {
                _estado.value = _estado.value.copy(cargando = false, guardando = false)
            }
        }
    }
}

class FarmaciaRemotaViewModelFactory(
    private val repositorio: FarmaciaRemotaRepository,
    private val esAdministrador: Boolean
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FarmaciaRemotaViewModel::class.java))
        return FarmaciaRemotaViewModel(repositorio, esAdministrador) as T
    }
}
