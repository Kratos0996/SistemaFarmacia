package com.example.sistemafarmacia.dispositivo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.File

object FotosProducto {
    fun crearArchivo(contexto: Context, idMedicamento: Int): File {
        val directorio = File(contexto.filesDir, "fotos_productos")
        check(directorio.exists() || directorio.mkdirs()) { "No se pudo preparar la carpeta de fotografías" }
        return File.createTempFile("producto_${idMedicamento}_", ".jpg", directorio)
    }

    fun uri(contexto: Context, archivo: File): Uri =
        FileProvider.getUriForFile(contexto, "${contexto.packageName}.fileprovider", archivo)

    fun eliminarTemporal(contexto: Context, ruta: String?) {
        if (ruta == null) return
        runCatching {
            val archivo = File(ruta).canonicalFile
            val directorio = File(contexto.filesDir, "fotos_productos").canonicalFile
            if (archivo.parentFile == directorio) archivo.delete()
        }
    }

    fun esFotografiaValida(ruta: String?): Boolean {
        if (ruta == null) return false
        val archivo = File(ruta)
        if (!archivo.isFile || archivo.length() == 0L) return false
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(ruta, opciones)
        return opciones.outWidth > 0 && opciones.outHeight > 0
    }

    /** Miniatura acotada: no decodifica una foto completa de varios megapíxeles en cada tarjeta. */
    fun leerMiniatura(contexto: Context, direccion: String): ImageBitmap? = runCatching {
        val uri = Uri.parse(direccion)
        require(uri.scheme == "content" && uri.authority == "${contexto.packageName}.fileprovider")
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contexto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
        if (opciones.outWidth <= 0 || opciones.outHeight <= 0) return@runCatching null
        var escala = 1
        while (opciones.outWidth / escala > 512 || opciones.outHeight / escala > 512) escala *= 2
        val miniatura = contexto.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = escala })
        } ?: return@runCatching null
        val orientacion = runCatching {
            contexto.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matriz = Matrix().apply {
            when (orientacion) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
            }
        }
        val imagen = if (matriz.isIdentity) miniatura else
            Bitmap.createBitmap(miniatura, 0, 0, miniatura.width, miniatura.height, matriz, true)
        imagen.asImageBitmap()
    }.getOrNull()
}
