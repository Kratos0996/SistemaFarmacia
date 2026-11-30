package com.example.sistemafarmacia.ui.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.sistemafarmacia.dispositivo.FotosProducto
import com.example.sistemafarmacia.model.Medicamento
import java.io.File

@Composable
fun CapturarFotoProducto(
    medicamento: Medicamento,
    alGuardarFoto: (Int, String) -> Unit,
    alCancelar: () -> Unit
) {
    val contexto = LocalContext.current
    var rutaPendiente by rememberSaveable(medicamento.id) { mutableStateOf<String?>(null) }
    var capturando by rememberSaveable(medicamento.id) { mutableStateOf(false) }
    var permisoDenegado by rememberSaveable(medicamento.id) { mutableStateOf(false) }
    var mensaje by rememberSaveable(medicamento.id) { mutableStateOf<String?>(null) }
    val tieneCamara = remember(contexto) {
        contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    val contrato = remember {
        object : ActivityResultContracts.TakePicture() {
            override fun createIntent(context: Context, input: Uri): Intent =
                super.createIntent(context, input).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    clipData = ClipData.newRawUri("Fotografía del producto", input)
                }
        }
    }
    val camara = rememberLauncherForActivityResult(contrato) { tomada ->
        capturando = false
        val ruta = rutaPendiente
        if (tomada && FotosProducto.esFotografiaValida(ruta)) {
            val direccion = runCatching { FotosProducto.uri(contexto, File(ruta!!)).toString() }.getOrNull()
            if (direccion != null) {
                rutaPendiente = null
                alGuardarFoto(medicamento.id, direccion)
                alCancelar()
            } else {
                FotosProducto.eliminarTemporal(contexto, ruta)
                rutaPendiente = null
                mensaje = "No se pudo guardar la fotografía. Inténtalo de nuevo."
            }
        } else {
            FotosProducto.eliminarTemporal(contexto, ruta)
            rutaPendiente = null
            mensaje = if (tomada) "La cámara no devolvió una fotografía válida. Inténtalo de nuevo." else
                "Captura cancelada. La fotografía anterior se conserva."
        }
    }
    val abrirCamara = {
        if (!capturando) {
            try {
                FotosProducto.eliminarTemporal(contexto, rutaPendiente)
                val archivo = FotosProducto.crearArchivo(contexto, medicamento.id)
                rutaPendiente = archivo.absolutePath
                val uri = FotosProducto.uri(contexto, archivo)
                mensaje = null
                permisoDenegado = false
                capturando = true
                camara.launch(uri)
            } catch (_: ActivityNotFoundException) {
                FotosProducto.eliminarTemporal(contexto, rutaPendiente)
                rutaPendiente = null
                capturando = false
                mensaje = "No hay una aplicación de cámara disponible en este dispositivo."
            } catch (_: Exception) {
                FotosProducto.eliminarTemporal(contexto, rutaPendiente)
                rutaPendiente = null
                capturando = false
                mensaje = "No se pudo abrir la cámara. Revisa el permiso e inténtalo de nuevo."
            }
        }
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) abrirCamara()
        else {
            permisoDenegado = true
            mensaje = "Permiso de cámara denegado. Puedes concederlo al reintentar o desde los ajustes. El catálogo sigue disponible."
        }
    }

    AlertDialog(
        onDismissRequest = { if (!capturando) alCancelar() },
        icon = { Icon(Icons.Default.PhotoCamera, null) },
        title = { Text("Fotografía de ${medicamento.nombre}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Fotografía el envase y su etiqueta para identificar este producto en el catálogo. La imagen se guarda en este dispositivo y queda asociada al medicamento.")
                if (medicamento.fotoUri != null) {
                    FotoProducto(medicamento.fotoUri, medicamento.nombre, medicamento.categoria,
                        Modifier.fillMaxWidth().height(160.dp))
                    Text("La fotografía actual se conserva si cancelas la captura.", style = MaterialTheme.typography.bodySmall)
                }
                if (!tieneCamara) Text("Este dispositivo no tiene cámara. Puedes continuar usando el inventario.")
                mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                if (permisoDenegado) {
                    TextButton(onClick = {
                        runCatching {
                            contexto.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${contexto.packageName}")))
                        }.onFailure { mensaje = "Abre los ajustes del dispositivo y concede el permiso de cámara a GestorPharma." }
                    }) { Text("Abrir ajustes") }
                }
            }
        },
        confirmButton = {
            if (tieneCamara) Button(enabled = !capturando, onClick = {
                if (ContextCompat.checkSelfPermission(contexto, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    abrirCamara()
                } else permiso.launch(Manifest.permission.CAMERA)
            }) { Text(if (capturando) "Capturando…" else "Tomar foto") }
        },
        dismissButton = {
            TextButton(enabled = !capturando, onClick = {
                FotosProducto.eliminarTemporal(contexto, rutaPendiente)
                alCancelar()
            }) { Text("Cancelar") }
        }
    )
}
