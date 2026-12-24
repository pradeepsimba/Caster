package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import mano.algo.caster.server.ServerState

/** Black-on-white QR code [Bitmap] for [text]; white margin included so phone cameras can find the edges. */
internal fun qrAndroidBitmap(text: String, sizePx: Int = 512): Bitmap {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, sizePx, sizePx, mapOf(EncodeHintType.MARGIN to 2),
    )
    val pixels = IntArray(sizePx * sizePx) { i ->
        if (matrix.get(i % sizePx, i / sizePx)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
}

/** Black-on-white QR code for [text]; white margin included so phone cameras can find the edges. */
internal fun qrBitmap(text: String, sizePx: Int = 512): ImageBitmap =
    qrAndroidBitmap(text, sizePx).asImageBitmap()

/** Saves a PNG QR code for [text] into the device Downloads folder; returns a status message. */
internal fun saveQrToDownloads(context: Context, text: String, sizePx: Int = 512): Result<String> = runCatching {
    val bmp = qrAndroidBitmap(text, sizePx)
    val fileName = "caster_qr_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create Downloads entry")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Failed to encode PNG" }
            } ?: error("Could not open output stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
        "Saved $fileName to Downloads"
    } else {
        @Suppress("DEPRECATION")
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = if (downloadsDir != null && (downloadsDir.exists() || downloadsDir.mkdirs()) && downloadsDir.canWrite()) {
            downloadsDir
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        }
        val outFile = java.io.File(targetDir, fileName)
        outFile.outputStream().use { out ->
            check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Failed to encode PNG" }
        }
        MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
        "Saved ${outFile.name}"
    }
}

/** Renders a PNG QR code for [text] into app cache and returns a content [Uri] safe to share. */
internal fun createShareableQrUri(context: Context, text: String, sizePx: Int = 512): Result<Uri> = runCatching {
    val bmp = qrAndroidBitmap(text, sizePx)
    val shareDir = java.io.File(context.cacheDir, "qr_share").apply {
        check(exists() || mkdirs()) { "Could not create share directory" }
    }
    val outFile = java.io.File(shareDir, "caster_qr.png")
    outFile.outputStream().use { out ->
        check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Failed to encode PNG" }
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
}

/**
 * Everything about reaching this phone from another screen, kept out of the Home page: a QR code for a TV, tablet or laptop
 * camera, and the address to type, with the few notes that matter (a hotspot, a name or port that had to change).
 */
@Composable
fun ConnectScreenDialog(state: ServerState.Running, onDismiss: () -> Unit) {
    // Always the numbers: a ".local" name can't be opened by Android or Fire TV, the numbers work everywhere.
    val context = LocalContext.current
    val url = state.baseUrl
    val image by androidx.compose.runtime.produceState<ImageBitmap?>(initialValue = null, url) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { qrBitmap(url) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Caster address", url))
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Copy address") }
        },
        title = { Text("Connect a screen", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Scan this with the camera of a TV, tablet or computer, or copy the address to type it.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                val qr = image
                if (qr != null) {
                    Image(
                        bitmap = qr,
                        contentDescription = "QR code to open Caster",
                        modifier = Modifier.size(220.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(6.dp),
                    )
                } else {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.size(220.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
                    )
                }
                SelectionContainer {
                    Text(
                        url,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (state.nameChanged || state.portChanged) {
                    Text(
                        "The usual name or port was busy on this network, so another one is used. Details are in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    "Both devices must be on the same Wi-Fi. You approve each new screen on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
