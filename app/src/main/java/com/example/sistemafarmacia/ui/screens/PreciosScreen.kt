package com.example.sistemafarmacia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.viewmodel.EstadoTasaCambio
import java.text.NumberFormat
import java.util.Locale

@Composable
fun PreciosScreen(
    estado: EstadoTasaCambio,
    medicamentos: List<Medicamento>,
    alReintentar: () -> Unit
) {
    var seleccionadoId by rememberSaveable { mutableStateOf<Int?>(null) }
    var menuAbierto by remember { mutableStateOf(false) }
    val seleccionado = medicamentos.firstOrNull { it.id == seleccionadoId } ?: medicamentos.firstOrNull()
    val tasa = estado.tasa
    val abrirEnlace = LocalUriHandler.current
    val formato = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO")).apply {
        minimumFractionDigits = 2; maximumFractionDigits = 2
    } }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.CurrencyExchange, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Text("Precios en perspectiva", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Text("Consulta el equivalente aproximado en dólares de un medicamento. Los precios de compra y del carrito se mantienen en pesos colombianos.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (estado.cargando) item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text("Consultando tasa de cambio…")
            }
        }
        estado.error?.let { error -> item {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    if (tasa != null) Text("Se conserva la última tasa guardada y su fecha de actualización.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = alReintentar, enabled = !estado.cargando) { Text("Reintentar") }
                }
            }
        } }
        if (tasa != null && tasa.copPorUsd.isFinite() && tasa.copPorUsd > 0) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1 USD = ${formato.format(tasa.copPorUsd)} COP", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Última actualización: ${tasa.actualizacionUtc}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (tasa.desdeCache) Text("Tasa guardada en este dispositivo", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        TextButton(onClick = alReintentar, enabled = !estado.cargando) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(24.dp))
                            Text("Consultar actualización", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            if (medicamentos.isEmpty()) item {
                Text("El inventario está vacío. Cuando haya medicamentos disponibles podrás consultar su referencia en dólares.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Elige un medicamento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Box {
                        OutlinedButton(onClick = { menuAbierto = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(seleccionado?.nombre.orEmpty(), modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = menuAbierto, onDismissRequest = { menuAbierto = false }) {
                            medicamentos.forEach { medicamento ->
                                DropdownMenuItem(text = { Text(medicamento.nombre) }, onClick = {
                                    seleccionadoId = medicamento.id
                                    menuAbierto = false
                                })
                            }
                        }
                    }
                    seleccionado?.let { medicamento ->
                        val cop = medicamento.precio.filter(Char::isDigit).toLongOrNull()
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(medicamento.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Precio: ${medicamento.precio} COP", style = MaterialTheme.typography.bodyLarge)
                                if (cop != null && cop > 0) {
                                    Text("Referencia: ${String.format(Locale.US, "%.2f", cop / tasa.copPorUsd)} USD",
                                        style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold)
                                }
                                Text("Valor orientativo según la tasa mostrada; el cobro se realiza en COP.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else if (!estado.cargando && estado.error == null) item {
            Text("Todavía no hay una tasa disponible.")
            TextButton(onClick = alReintentar) { Text("Consultar tasa") }
        }
        item {
            TextButton(onClick = { abrirEnlace.openUri("https://www.exchangerate-api.com") }) {
                Text("Datos: ExchangeRate-API")
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(20.dp))
            }
        }
    }
}
