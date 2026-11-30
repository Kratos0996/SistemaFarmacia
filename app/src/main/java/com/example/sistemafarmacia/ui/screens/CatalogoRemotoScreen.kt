package com.example.sistemafarmacia.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sistemafarmacia.data.remote.DatosMedicamentoRemoto
import com.example.sistemafarmacia.data.remote.MedicamentoRemotoDto
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.ui.components.FormularioMedicamento
import com.example.sistemafarmacia.ui.util.IconosCategoria
import com.example.sistemafarmacia.viewmodel.EstadoFarmaciaRemota
import java.util.Locale

@Composable
fun CatalogoRemotoScreen(
    estado: EstadoFarmaciaRemota,
    alReintentar: () -> Unit,
    alCrear: (DatosMedicamentoRemoto) -> Unit,
    alEditar: (String, DatosMedicamentoRemoto) -> Unit,
    alEliminar: (String) -> Unit,
    alGuardarEnInventario: (MedicamentoRemotoDto) -> Unit,
    alLimpiarMensaje: () -> Unit
) {
    var mostrarFormulario by remember { mutableStateOf(false) }
    var medicamentoEditar by remember { mutableStateOf<MedicamentoRemotoDto?>(null) }
    var medicamentoEliminar by remember { mutableStateOf<MedicamentoRemotoDto?>(null) }
    val ocupado = estado.cargando || estado.guardando

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudSync, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Text("Catálogo en línea", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 10.dp))
                IconButton(onClick = alReintentar, enabled = !ocupado) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualizar catálogo", modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Administra los medicamentos compartidos en línea. Guarda un producto en el inventario para que tus clientes lo encuentren en la tienda.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { medicamentoEditar = null; mostrarFormulario = true },
                enabled = !ocupado, modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(24.dp))
                Text("Nuevo medicamento en línea", modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (ocupado) item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(if (estado.guardando) "Guardando cambios…" else "Consultando medicamentos…")
            }
        }
        estado.error?.let { error -> item {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = alReintentar, enabled = !ocupado) { Text("Reintentar") }
                }
            }
        } }
        estado.mensaje?.let { mensaje -> item {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(mensaje, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    TextButton(onClick = alLimpiarMensaje, enabled = !ocupado) { Text("Cerrar") }
                }
            }
        } }
        if (!estado.cargando && estado.error == null && estado.medicamentos.isEmpty()) item {
            Text("Aún no hay medicamentos en el catálogo en línea. Registra el primero para comenzar.",
                modifier = Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(estado.medicamentos, key = { it.id }) { medicamento ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(IconosCategoria.porCategoria(medicamento.categoria), contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(medicamento.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(medicamento.categoria, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { medicamentoEditar = medicamento; mostrarFormulario = true }, enabled = !ocupado) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar ${medicamento.nombre}", modifier = Modifier.size(24.dp))
                        }
                        IconButton(onClick = { medicamentoEliminar = medicamento }, enabled = !ocupado) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar ${medicamento.nombre}",
                                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(24.dp))
                        }
                    }
                    if (medicamento.descripcion.isNotBlank()) Text(medicamento.descripcion,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(precioRemoto(medicamento.precio), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (medicamento.enOferta) Text("En oferta", color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(onClick = { alGuardarEnInventario(medicamento) }, enabled = !ocupado,
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text("Guardar en inventario", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }

    if (mostrarFormulario && !ocupado) {
        val editando = medicamentoEditar
        FormularioMedicamento(
            medicamentoEditar = editando?.let { Medicamento(
                id = 0, nombre = it.nombre, descripcion = it.descripcion,
                precio = precioRemoto(it.precio), categoria = it.categoria, enOferta = it.enOferta
            ) },
            alCancelar = { mostrarFormulario = false },
            alGuardar = { medicamento ->
                val datos = DatosMedicamentoRemoto(
                    medicamento.nombre, medicamento.descripcion,
                    medicamento.precio.filter(Char::isDigit).toLongOrNull() ?: 0,
                    medicamento.categoria, medicamento.enOferta
                )
                if (editando == null) alCrear(datos) else alEditar(editando.id, datos)
                mostrarFormulario = false
            }
        )
    }
    medicamentoEliminar?.let { medicamento ->
        AlertDialog(
            onDismissRequest = { if (!ocupado) medicamentoEliminar = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Eliminar del catálogo en línea") },
            text = { Text("¿Eliminar '${medicamento.nombre}' del catálogo en línea? Las copias guardadas en tu inventario se conservarán.") },
            confirmButton = {
                Button(onClick = { alEliminar(medicamento.id); medicamentoEliminar = null }, enabled = !ocupado) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { medicamentoEliminar = null }, enabled = !ocupado) { Text("Cancelar") } }
        )
    }
}

private fun precioRemoto(valor: Long): String = "$" + String.format(Locale.US, "%,d", valor).replace(',', '.')
