package org.stuvvion.stuvpayments.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.auth.AuthFlow
import org.stuvvion.stuvpayments.app.auth.LockScreen
import org.stuvvion.stuvpayments.app.auth.noticeUse
import org.stuvvion.stuvpayments.app.core.auth.SessionState
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.stuvvion.stuvpayments.app.navigation.AppNavigation
import org.stuvvion.stuvpayments.app.ui.AmbientBackground
import org.stuvvion.stuvpayments.app.ui.GlassTheme

/** Interfaz de STUVVION Payments. Sesión y contratos viven en sharedLogic; la identidad la emite Management. */
@Composable
fun App(container: AppContainer) {
    val session = container.session
    val scope = rememberCoroutineScope()
    val state by session.state.collectAsState()
    var appearance by remember { mutableStateOf("system") }

    val lock = container.lock
    val enabledFor by lock.enabledFor.collectAsState()
    val locked by lock.locked.collectAsState()

    LaunchedEffect(Unit) { session.start() }
    // Entrar con la contraseña también desbloquea.
    LaunchedEffect(state) { if (state is SessionState.SigningIn) lock.opened() }
    LaunchedEffect(enabledFor) { while (enabledFor != null) { delay(15.seconds); lock.lockIfIdle() } }

    GlassTheme(appearance) {
        AmbientBackground {
            Surface(Modifier.fillMaxSize().safeContentPadding().noticeUse(lock::used), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                when (val s = state) {
                    SessionState.Unknown -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                    }
                    // La misma llamada para los dos estados: si el formulario saliera de pantalla mientras entra, se cancelaría su propia petición.
                    SessionState.SigningIn, is SessionState.SignedOut -> AuthFlow(container, (s as? SessionState.SignedOut)?.message, s is SessionState.SigningIn, "STUVVION Payments")
                    is SessionState.SignedIn -> if (locked && enabledFor == s.user.userId) LockScreen(lock, s.user.username) { scope.launch { container.signOut() } }
                    else AppNavigation(s.user, container, appearance, { appearance = it }) { scope.launch { container.signOut() } }
                }
            }
        }
    }
}
