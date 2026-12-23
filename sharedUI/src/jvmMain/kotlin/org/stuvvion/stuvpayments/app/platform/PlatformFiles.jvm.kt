package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onPicked)
    return {
        val dialog = FileDialog(null as Frame?, "Elegir archivo", FileDialog.LOAD).apply {
            if (extensions.isNotEmpty()) {
                setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in extensions } // macOS
                file = extensions.joinToString(";") { "*.$it" } // Windows
            }
            isVisible = true
        }
        dialog.files.firstOrNull()?.let { f -> scope.launch { current(PickedFile(f.name, withContext(Dispatchers.IO) { f.readBytes() })) } }
    }
}

@Composable
actual fun rememberFileSaver(): suspend (name: String, bytes: ByteArray) -> String? = ::save

private suspend fun save(name: String, bytes: ByteArray): String? {
    val dialog = FileDialog(null as Frame?, "Guardar archivo", FileDialog.SAVE).apply { file = name; isVisible = true }
    val chosen = dialog.file ?: return null
    val target = File(dialog.directory, if ('.' in chosen) chosen else "$chosen.${name.substringAfterLast('.')}")
    return withContext(Dispatchers.IO) { try { target.writeBytes(bytes); null } catch (_: IOException) { "No se pudo guardar. Comprueba que el archivo no esté abierto en otro programa" } }
}
