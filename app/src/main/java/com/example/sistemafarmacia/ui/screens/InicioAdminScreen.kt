package com.example.sistemafarmacia.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sistemafarmacia.model.Usuario

@Composable
fun InicioAdminScreen(
    usuarioActual: Usuario?,
    totalProductos: Int,
    alIrInventario: () -> Unit,
    alIrDatosRemotos: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Panel de administración", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Bienvenido, ${usuarioActual?.nombreCompleto.orEmpty()}")
                Text("Administra los productos de GestorPharma y su catálogo en línea.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(onClick = alIrInventario, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Default.Inventory2, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("Inventario y fotografías", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("$totalProductos productos · registrar, editar, eliminar y asociar una foto",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Icon(Icons.Default.PhotoCamera, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Card(onClick = alIrDatosRemotos, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Default.CloudSync, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Catálogo remoto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Consulta y administra los productos publicados en línea. Requiere conexión.",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
