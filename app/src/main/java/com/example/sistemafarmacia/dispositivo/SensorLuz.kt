package com.example.sistemafarmacia.dispositivo

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

data class LecturaLuz(val disponible: Boolean, val lux: Float?, val escuchando: Boolean)

/** Lectura real de TYPE_LIGHT; sólo escucha mientras la pantalla está en primer plano. */
@Composable
fun recordarLuzAmbiental(habilitada: Boolean): LecturaLuz {
    val contexto = LocalContext.current.applicationContext
    val propietario = LocalLifecycleOwner.current
    val administrador = remember(contexto) {
        contexto.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val sensor = remember(administrador) { administrador?.getDefaultSensor(Sensor.TYPE_LIGHT) }
    var lux by remember { mutableStateOf<Float?>(null) }
    var escuchando by remember { mutableStateOf(false) }

    DisposableEffect(administrador, sensor, propietario, habilitada) {
        val oyente = object : SensorEventListener {
            override fun onSensorChanged(evento: SensorEvent) {
                val valor = evento.values.firstOrNull()
                if (valor != null && valor.isFinite() && valor >= 0f) lux = valor
            }
            override fun onAccuracyChanged(sensor: Sensor?, precision: Int) = Unit
        }
        fun detener() {
            administrador?.unregisterListener(oyente)
            escuchando = false
        }
        fun iniciar() {
            if (habilitada && sensor != null && !escuchando) {
                escuchando = administrador?.registerListener(oyente, sensor, SensorManager.SENSOR_DELAY_NORMAL) == true
            }
        }
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_RESUME -> iniciar()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> detener()
                else -> Unit
            }
        }
        propietario.lifecycle.addObserver(observador)
        if (propietario.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) iniciar()
        onDispose {
            propietario.lifecycle.removeObserver(observador)
            detener()
        }
    }
    return LecturaLuz(disponible = sensor != null, lux = lux, escuchando = escuchando)
}
