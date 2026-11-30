package com.example.sistemafarmacia.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "cart_items",
    primaryKeys = ["username", "medicamentoId"],
    indices = [Index("medicamentoId")],
    foreignKeys = [ForeignKey(
        entity = MedicamentoEntity::class,
        parentColumns = ["id"],
        childColumns = ["medicamentoId"],
        onDelete = ForeignKey.CASCADE
    ), ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["username"],
        childColumns = ["username"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class CartItemEntity(
    val username: String,
    val medicamentoId: Int,
    val quantity: Int
)

// Detalle del carrito para calcular el pedido dentro de la transacción.
data class DetalleCarrito(
    val nombre: String,
    val precio: String,
    val cantidad: Int
)
