package com.example.sistemafarmacia.model

enum class Rol(val nombre: String) {
    CLIENTE("Cliente"),
    ADMINISTRADOR("Administrador");

    companion object {
        fun desdeNombreGuardado(nombre: String): Rol = entries.firstOrNull {
            it.nombre.equals(nombre, ignoreCase = true) || it.name.equals(nombre, ignoreCase = true)
        } ?: CLIENTE
    }
}
