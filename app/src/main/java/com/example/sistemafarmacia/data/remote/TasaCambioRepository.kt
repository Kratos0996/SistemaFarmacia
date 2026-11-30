package com.example.sistemafarmacia.data.remote

import android.content.Context
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.http.GET

data class TasaCambio(
    val copPorUsd: Double,
    val actualizacionUtc: String,
    val desdeCache: Boolean
)

data class RespuestaTasaCambio(
    @SerializedName("result") val resultado: String?,
    @SerializedName("base_code") val monedaBase: String?,
    @SerializedName("rates") val tasas: Map<String, Double>?,
    @SerializedName("time_last_update_utc") val actualizacionUtc: String?,
    @SerializedName("time_next_update_unix") val siguienteActualizacion: Long = 0
)

interface TasaCambioApi {
    @GET("v6/latest/USD")
    suspend fun obtenerTasa(): RespuestaTasaCambio
}

/** Segunda API independiente. El dato es referencial y nunca modifica precios del catálogo. */
class TasaCambioRepository(context: Context) {
    private val preferencias = context.applicationContext.getSharedPreferences("tasa_cambio_api", Context.MODE_PRIVATE)
    private val api by lazy {
        ClienteRetrofit.crear("https://open.er-api.com/").create(TasaCambioApi::class.java)
    }

    fun ultimaGuardada(): TasaCambio? {
        val valor = preferencias.getString("cop_por_usd", null)?.toDoubleOrNull() ?: return null
        val fecha = preferencias.getString("actualizacion_utc", null) ?: return null
        if (!valor.isFinite() || valor <= 0 || fecha.isBlank()) return null
        return TasaCambio(valor, fecha, desdeCache = true)
    }

    suspend fun obtener(): TasaCambio = withContext(Dispatchers.IO) {
        val ahora = System.currentTimeMillis() / 1_000
        val guardada = ultimaGuardada()
        if (guardada != null && ahora < preferencias.getLong("valida_hasta", 0)) return@withContext guardada

        val respuesta = api.obtenerTasa()
        val cop = respuesta.tasas?.get("COP")
        check(respuesta.resultado == "success" && respuesta.monedaBase == "USD" &&
            cop != null && cop.isFinite() && cop > 0 && !respuesta.actualizacionUtc.isNullOrBlank()) {
            "El servicio no devolvió una tasa USD/COP válida"
        }
        // La fecha mostrada siempre es la recibida del proveedor, nunca una fecha inventada.
        // Se respeta su próxima actualización y se limita la caché a 24 horas.
        val caducidad = if (respuesta.siguienteActualizacion > ahora) {
            minOf(respuesta.siguienteActualizacion, ahora + 86_400)
        } else ahora + 3_600
        preferencias.edit()
            .putString("cop_por_usd", cop.toString())
            .putString("actualizacion_utc", respuesta.actualizacionUtc)
            .putLong("valida_hasta", caducidad)
            .apply()
        TasaCambio(cop, respuesta.actualizacionUtc!!, desdeCache = false)
    }
}
