package com.example.sistemafarmacia.data.remote

/** El precio remoto se expresa en pesos colombianos enteros, sin formato visual. */
data class MedicamentoRemotoDto(
    val id: String = "",
    val nombre: String = "",
    val descripcion: String = "",
    val precio: Long = 0,
    val categoria: String = "",
    val enOferta: Boolean = false
)

data class DatosMedicamentoRemoto(
    val nombre: String,
    val descripcion: String,
    val precio: Long,
    val categoria: String,
    val enOferta: Boolean = false
)
