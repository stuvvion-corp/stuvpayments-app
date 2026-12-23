package org.stuvvion.stuvpayments.app.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.lock.AppLock
import org.stuvvion.stuvpayments.app.ui.BrandLogo

@Composable
fun LockScreen(lock: AppLock, username: String, onPassword: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun unlock() {
        if (busy) return
        busy = true; failed = false
        scope.launch { failed = !lock.unlock(); busy = false }
    }
    LaunchedEffect(Unit) { unlock() }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        BrandLogo(Modifier.height(28.dp))
        Text("Sesión bloqueada", style = MaterialTheme.typography.headlineSmall)
        Text(username, style = MaterialTheme.typography.bodyMedium)
        if (failed) Text("No se pudo comprobar tu huella", color = MaterialTheme.colorScheme.error)
        Button(enabled = !busy, onClick = ::unlock) { Text(if (busy) "Esperando…" else "Entrar con ${lock.biometrics.name}") }
        TextButton(onClick = onPassword) { Text("Usar correo y contraseña") }
    }
}

/** Avisa de cada movimiento del puntero o tecla, sin consumirlos. */
internal fun Modifier.noticeUse(onUse: () -> Unit): Modifier = onPreviewKeyEvent { onUse(); false }
    .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); onUse() } } }
