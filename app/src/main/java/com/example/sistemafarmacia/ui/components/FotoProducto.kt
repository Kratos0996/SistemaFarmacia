package com.example.sistemafarmacia.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.sistemafarmacia.dispositivo.FotosProducto
import com.example.sistemafarmacia.ui.util.IconosCategoria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FotoProducto(fotoUri: String?, nombre: String, categoria: String, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current.applicationContext
    val imagen by produceState<ImageBitmap?>(null, fotoUri) {
        value = null
        if (!fotoUri.isNullOrBlank()) {
            value = withContext(Dispatchers.IO) { FotosProducto.leerMiniatura(contexto, fotoUri) }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (imagen != null) {
            Image(imagen!!, contentDescription = "Fotografía de $nombre",
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(IconosCategoria.porCategoria(categoria), contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        }
    }
}
