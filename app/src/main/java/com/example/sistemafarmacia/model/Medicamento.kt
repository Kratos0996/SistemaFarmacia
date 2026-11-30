package com.example.sistemafarmacia.model

data class Medicamento(
    val id: Int,
    val nombre: String,
    val descripcion: String,
    val precio: String,
    val calificacion: String = "4.8",
    val enOferta: Boolean = false,
    val imagenEmoji: String = "💊",
    val imagenRes: Int? = null,
    val categoria: String = "Medicamentos",
    // Se incorpora desde FotoMedicamentoEntity al estado de presentación, sin alterar
    // el esquema histórico de medicamentos ni persistir recursos Android.
    val fotoUri: String? = null
)
