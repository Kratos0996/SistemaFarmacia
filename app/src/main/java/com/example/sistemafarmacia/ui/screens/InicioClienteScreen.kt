package com.example.sistemafarmacia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sistemafarmacia.dispositivo.recordarLuzAmbiental
import com.example.sistemafarmacia.model.Categoria
import com.example.sistemafarmacia.model.Medicamento
import com.example.sistemafarmacia.model.Usuario
import kotlin.math.roundToInt

private val ColoresLecturaNocturna = darkColorScheme(
    primary = Color(0xFF79E5D4), onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF124B42), onPrimaryContainer = Color(0xFFC5FFF0),
    secondary = Color(0xFF88D3EF), secondaryContainer = Color(0xFF193F50),
    onSecondaryContainer = Color(0xFFD8F5FF),
    tertiary = Color(0xFFFFB9B0), tertiaryContainer = Color(0xFF613B38),
    onTertiaryContainer = Color(0xFFFFDAD5),
    background = Color(0xFF10191B), onBackground = Color(0xFFF2F8F8),
    surface = Color(0xFF182326), onSurface = Color(0xFFF2F8F8),
    surfaceVariant = Color(0xFF293B3F), onSurfaceVariant = Color(0xFFDAE5E7)
)

@Composable
fun InicioClienteScreen(
    usuarioActual: Usuario?,
    listaCategorias: List<Categoria>,
    categoriaSeleccionada: String?,
    alSeleccionarCategoria: (String) -> Unit,
    medicamentosFiltrados: List<Medicamento>,
    cantidadesCarrito: Map<Int, Int>,
    alAumentar: (Int) -> Unit,
    alDisminuir: (Int) -> Unit
) {
    var adaptarLuz by rememberSaveable { mutableStateOf(true) }
    var pocaLuz by remember { mutableStateOf(false) }
    val lectura = recordarLuzAmbiental(adaptarLuz)
    LaunchedEffect(lectura.lux, adaptarLuz) {
        val lux = lectura.lux
        if (!adaptarLuz) pocaLuz = false
        else if (lux != null) {
            // Histéresis: evita cambios continuos cerca del umbral.
            if (lux < 40f) pocaLuz = true
            else if (lux > 70f) pocaLuz = false
        }
    }
    val usarModoLectura = adaptarLuz && lectura.disponible && pocaLuz
    val coloresOriginales = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = if (usarModoLectura) ColoresLecturaNocturna else coloresOriginales) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BrightnessAuto, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
                        Text("Lectura adaptable", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = adaptarLuz,
                            onCheckedChange = { adaptarLuz = it },
                            enabled = lectura.disponible,
                            modifier = Modifier.semantics { contentDescription = "Adaptar catálogo a la luz ambiental" }
                        )
                    }
                    val estado = when {
                        !lectura.disponible -> "Este dispositivo no tiene sensor de luz. Se conserva el tema habitual."
                        !adaptarLuz -> "Adaptación desactivada. Se conserva el tema habitual."
                        lectura.lux == null -> "Esperando una lectura del sensor de luz…"
                        usarModoLectura -> "${lectura.lux.roundToInt()} lux · modo de lectura con poca luz activo"
                        else -> "${lectura.lux.roundToInt()} lux · iluminación normal"
                    }
                    Text(estado, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Con poca luz, el catálogo usa un fondo oscuro y texto de alto contraste para leer las etiquetas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
            Box(Modifier.weight(1f)) {
                InicioScreen(usuarioActual, listaCategorias, categoriaSeleccionada, alSeleccionarCategoria,
                    medicamentosFiltrados, cantidadesCarrito, alAumentar, alDisminuir)
            }
        }
    }
}
