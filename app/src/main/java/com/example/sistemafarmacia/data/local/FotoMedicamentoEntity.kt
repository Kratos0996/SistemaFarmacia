package com.example.sistemafarmacia.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** La imagen permanece en el almacenamiento privado de la app; Room guarda su URI. */
@Entity(
    tableName = "fotos_medicamentos",
    foreignKeys = [ForeignKey(
        entity = MedicamentoEntity::class,
        parentColumns = ["id"],
        childColumns = ["medicamentoId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class FotoMedicamentoEntity(
    @PrimaryKey val medicamentoId: Int,
    val uri: String
)
