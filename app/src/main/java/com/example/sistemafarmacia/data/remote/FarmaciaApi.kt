package com.example.sistemafarmacia.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface FarmaciaApi {
    @GET("Medicamentos")
    suspend fun obtenerMedicamentos(): List<MedicamentoRemotoDto>

    @POST("Medicamentos")
    suspend fun crearMedicamento(
        @Header("Authorization") autorizacion: String?,
        @Body medicamento: DatosMedicamentoRemoto
    ): MedicamentoRemotoDto

    @PUT("Medicamentos/{id}")
    suspend fun editarMedicamento(
        @Path("id") id: String,
        @Header("Authorization") autorizacion: String?,
        @Body medicamento: DatosMedicamentoRemoto
    ): MedicamentoRemotoDto

    @DELETE("Medicamentos/{id}")
    suspend fun eliminarMedicamento(
        @Path("id") id: String,
        @Header("Authorization") autorizacion: String?
    )
}
