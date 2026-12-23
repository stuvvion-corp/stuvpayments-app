package org.stuvvion.stuvpayments.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import org.stuvvion.stuvpayments.app.core.auth.AuthTokens
import org.stuvvion.stuvpayments.app.core.auth.TokenStore
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.lock.Biometrics
import org.stuvvion.stuvpayments.app.core.storage.InMemorySecureStorage
import org.stuvvion.stuvpayments.app.di.AppContainer

@OptIn(ExperimentalTestApi::class)
class LoginTest {
    /** La respuesta tarda: la petición debe sobrevivir al cambio de pantalla. El primer intento falla y el segundo entra. */
    @Test fun aSlowSignInCompletesAndAFailedOneExplainsWhy() {
        val attempts = AtomicInteger()
        val payload = Base64.UrlSafe.encode("""{"sub":"u","email":"ana@example.com","org_id":"o","role":"MEMBER"}""".encodeToByteArray())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/v1/tenant/auth/login") { x ->
                Thread.sleep(300)
                val first = attempts.getAndIncrement() == 0
                val body = (if (first) "{}" else """{"accessToken":"h.$payload.s","refreshToken":"r","expiresInSeconds":3600}""").encodeToByteArray()
                x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(if (first) 401 else 200, body.size.toLong()); x.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            runComposeUiTest {
                val url = "http://127.0.0.1:${server.address.port}"
                setContent { App(AppContainer(EnvironmentConfig(AppEnvironment.DEV, url, url), InMemorySecureStorage())) }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                fun signIn() { onAllNodes(hasSetTextAction())[1].performTextInput("clave"); onNode(hasText("Iniciar sesión") and hasClickAction()).performClick() }
                see("Iniciar sesión")
                onAllNodes(hasSetTextAction())[0].performTextInput("ana@example.com")
                signIn(); see("Correo o contraseña incorrectos")
                signIn(); see("ana@example.com"); see("Nuevo cobro")
            }
        } finally { server.stop(0) }
    }

    @Test fun aLockedSessionShowsNothingUntilTheFingerprintIsVerified() {
        var answer = false
        val reader = object : Biometrics {
            override val name = "Touch ID"
            override suspend fun available() = true
            override suspend fun verify(reason: String) = answer
        }
        val payload = Base64.UrlSafe.encode("""{"sub":"u","email":"ana@example.com","org_id":"o","role":"OWNER"}""".encodeToByteArray())
        val storage = InMemorySecureStorage().apply { put("biometric-lock-user", "u"); TokenStore(this).save(AuthTokens("h.$payload.s", "r", Long.MAX_VALUE)) }
        runComposeUiTest {
            setContent { App(AppContainer(EnvironmentConfig(AppEnvironment.DEV, "http://127.0.0.1:1", "http://127.0.0.1:1"), storage, biometrics = reader)) }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("No se pudo comprobar tu huella")
            assertEquals(0, onAllNodesWithText("Nuevo cobro").fetchSemanticsNodes().size)
            answer = true
            onNode(hasText("Entrar con Touch ID") and hasClickAction()).performClick()
            see("Nuevo cobro")
        }
    }
}
