package com.example.sistemafarmacia.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sistemafarmacia.data.remote.TasaCambio
import com.example.sistemafarmacia.data.remote.TasaCambioRepository
import com.example.sistemafarmacia.data.remote.mensajeErrorRemoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadoTasaCambio(
    val tasa: TasaCambio? = null,
    val cargando: Boolean = false,
    val error: String? = null
)

class TasaCambioViewModel(private val repositorio: TasaCambioRepository) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoTasaCambio(tasa = repositorio.ultimaGuardada()))
    val estado = _estado.asStateFlow()

    init { cargar() }

    fun cargar() {
        if (_estado.value.cargando) return
        _estado.value = _estado.value.copy(cargando = true, error = null)
        viewModelScope.launch {
            try {
                _estado.value = _estado.value.copy(tasa = repositorio.obtener())
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (error: Exception) {
                // Conserva el último dato y su fecha real; el error avisa que no se actualizó.
                _estado.value = _estado.value.copy(error = mensajeErrorRemoto(error))
            } finally {
                _estado.value = _estado.value.copy(cargando = false)
            }
        }
    }
}

class TasaCambioViewModelFactory(private val repositorio: TasaCambioRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(TasaCambioViewModel::class.java))
        return TasaCambioViewModel(repositorio) as T
    }
}
