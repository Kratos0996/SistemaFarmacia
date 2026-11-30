package com.example.sistemafarmacia.data.remote

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import java.lang.reflect.Type

/** Normaliza campos ausentes o null sin exponer strings nulos a las pantallas Compose. */
class DeserializadorMedicamento : JsonDeserializer<MedicamentoRemotoDto> {
    override fun deserialize(json: JsonElement?, tipo: Type?, contexto: JsonDeserializationContext?): MedicamentoRemotoDto {
        val objeto = json?.takeIf { it.isJsonObject }?.asJsonObject ?: return MedicamentoRemotoDto()
        fun texto(campo: String): String {
            val valor = objeto.get(campo)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
            return if (valor?.isString == true) valor.asString.trim() else ""
        }
        val id = objeto.get("id")?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.let {
            if (it.isString || it.isNumber) it.asString else ""
        }.orEmpty()
        val precio = objeto.get("precio")?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.let {
            if (it.isNumber || it.isString) it.asString.toLongOrNull() else null
        } ?: 0L
        val oferta = objeto.get("enOferta")?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.let {
            it.isBoolean && it.asBoolean
        } ?: false
        return MedicamentoRemotoDto(id, texto("nombre"), texto("descripcion"), precio, texto("categoria"), oferta)
    }
}
