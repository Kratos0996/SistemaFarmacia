package com.example.sistemafarmacia.data.remote

import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ClienteRetrofit {
    private val cliente = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    fun crear(urlBase: String): Retrofit {
        val limpia = urlBase.trim().trimEnd('/') + "/"
        require(limpia.startsWith("https://") || limpia.startsWith("http://")) {
            "La dirección de la API debe comenzar por https:// o http://"
        }
        return Retrofit.Builder()
            .baseUrl(limpia)
            .client(cliente)
            .addConverterFactory(GsonConverterFactory.create(
                GsonBuilder().registerTypeAdapter(MedicamentoRemotoDto::class.java, DeserializadorMedicamento()).create()
            ))
            .build()
    }
}
