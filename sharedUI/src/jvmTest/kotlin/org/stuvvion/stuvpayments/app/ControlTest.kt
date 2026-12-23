package org.stuvvion.stuvpayments.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.stuvvion.stuvpayments.app.core.auth.SessionUser
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.storage.InMemorySecureStorage
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.stuvvion.stuvpayments.app.features.control.auditLabel
import org.stuvvion.stuvpayments.app.features.control.parseDates
import org.stuvvion.stuvpayments.app.features.payments.ObligationDetailScreen
import org.stuvvion.stuvpayments.app.navigation.AppNavigation

@OptIn(ExperimentalTestApi::class)
class ControlTest {
    private val sent = CopyOnWriteArrayList<String>()

    private fun withServer(replies: Map<String, String>, test: (AppContainer) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x ->
                sent += "${x.requestMethod} ${x.requestURI.path} ${x.requestBody.readBytes().decodeToString()}".trim()
                val b = (replies[x.requestURI.path] ?: "[]").encodeToByteArray()
                x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) }
            }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}"
        try { test(AppContainer(EnvironmentConfig(AppEnvironment.DEV, url, url), InMemorySecureStorage())) } finally { server.stop(0) }
    }

    private fun detail(status: String, payments: String) = """{"obligation":{"id":"1","reference":"F-1","payerName":"Luz Paz","payerEmail":"l@x.ec","concept":"Pensión","amountCents":11500,"vatPercent":15,"status":"$status","paymentUrl":"https://x","createdAt":"2026-12-23T15:00:00Z"},"payments":[$payments]}"""

    @Test fun aCashPaymentAsksOnlyForTheMethod() = withServer(mapOf("/api/v1/obligations/1" to detail("PENDING", ""))) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = false, canWrite = true) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Registrar pago en caja"); onNodeWithText("Registrar pago en caja").performClick()
            see("Transferencia"); onNodeWithText("Transferencia").performClick()
            onNodeWithText("Ya cobré $115.00").performClick()
            waitUntil("envío", 10_000) { sent.any { it == """POST /api/v1/obligations/1/payments {"channel":"TRANSFER","amountCents":11500}""" } }
        }
    }

    @Test fun onlyTheOwnerCanRefundAndMustConfirm() {
        val pay = """{"id":"9","obligationId":"1","providerTransaction":"CI-1","amountCents":11500,"excess":false,"status":"APPROVED","approvedAt":"2026-12-23T15:00:00Z","channel":"CARD"}"""
        withServer(mapOf("/api/v1/obligations/1" to detail("PAID", pay), "/api/v1/payments/9/refund" to pay)) { app ->
            runComposeUiTest {
                setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = true, canWrite = true) } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                see("CI-1"); onNodeWithText("Devolver").performClick()
                see("a la tarjeta con la que se pagó"); assertTrue(sent.none { "refund" in it })
                onAllNodesWithText("Devolver")[1].performClick()
                see("Se confirmará cuando Nuvei avise"); assertEquals(1, sent.count { "refund" in it })
            }
            runComposeUiTest {
                setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = false, canWrite = true) } }
                waitUntil("pago", 10_000) { onAllNodesWithText("CI-1", substring = true).fetchSemanticsNodes().isNotEmpty() }
                assertEquals(0, onAllNodesWithText("Devolver").fetchSemanticsNodes().size)
            }
        }
    }

    @Test fun whoOnlyReadsSeesTheLogButNoActions() = withServer(mapOf("/api/v1/access/me" to """{"allowedNow":true,"readOnly":true}""",
        "/api/v1/audit" to """[{"id":3,"at":"2026-12-23T15:00:00Z","actor":"u1","email":"ana@x.ec","ip":"200.1.2.3","action":"POST /api/v1/payments/{id}/refund","target":"/x","status":403}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { AppNavigation(SessionUser("u1", "ana@x.ec", "o1", "MEMBER", scopes = emptyList()), app, "light", {}, {}) } }
            waitUntil("menú", 10_000) { onAllNodesWithText("Bitácora").fetchSemanticsNodes().isNotEmpty() }
            for (hidden in listOf("Nuevo cobro", "Asistente", "Nuvei", "Conexiones")) assertEquals(0, onAllNodesWithText(hidden).fetchSemanticsNodes().size, hidden)
            onNodeWithText("Bitácora").performClick()
            waitUntil("fila", 10_000) { onAllNodesWithText("200.1.2.3", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Devolver pago").assertExists(); onNodeWithText("Sin permiso").assertExists()
        }
    }

    @Test fun textsAndDates() {
        assertEquals("Quitar horario", auditLabel("DELETE /api/v1/access/schedules"))
        assertEquals("PUT /api/v1/nuevo", auditLabel("PUT /api/v1/nuevo"))
        assertEquals(listOf("2027-01-01", "2027-02-08"), parseDates("2027-01-01, 2027-02-08,")); assertEquals(null, parseDates("1/1/2027"))
    }
}
