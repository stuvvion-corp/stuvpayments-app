package org.stuvvion.stuvpayments.app.platform

import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun mime(extension: String) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase()) ?: "application/octet-stream"

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "archivo"
                    context.contentResolver.openInputStream(uri)?.use { PickedFile(name, it.readBytes()) }
                } catch (_: IOException) { null }
            }
            file?.let { current(it) }
        }
    }
    // Android filtra por tipo de contenido, y no todos los gestores conocen el de cada extensión (CSV sobre todo): se admite cualquiera.
    val types = remember(extensions) {
        val known = extensions.map(::mime)
        if (extensions.isEmpty() || "csv" in extensions || "application/octet-stream" in known) arrayOf("*/*") else known.toTypedArray()
    }
    return { launcher.launch(types) }
}

@Composable
actual fun rememberFileSaver(): suspend (name: String, bytes: ByteArray) -> String? {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<CompletableDeferred<android.net.Uri?>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { pending[0]?.complete(it) }
    return { name, bytes ->
        val chosen = CompletableDeferred<android.net.Uri?>().also { pending[0] = it }
        launcher.launch(name)
        chosen.await()?.let { uri ->
            withContext(Dispatchers.IO) {
                try {
                    val out = context.contentResolver.openOutputStream(uri, "wt")
                    if (out == null) "No se pudo guardar el archivo" else { out.use { it.write(bytes) }; null }
                } catch (_: IOException) { "No se pudo guardar el archivo" }
            }
        }
    }
}
