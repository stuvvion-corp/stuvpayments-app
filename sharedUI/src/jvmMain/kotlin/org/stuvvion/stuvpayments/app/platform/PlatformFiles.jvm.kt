package org.stuvvion.stuvpayments.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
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
