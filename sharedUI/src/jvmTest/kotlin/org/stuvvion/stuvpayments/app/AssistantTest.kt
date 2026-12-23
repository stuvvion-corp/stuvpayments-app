package org.stuvvion.stuvpayments.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.storage.InMemorySecureStorage
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.stuvvion.stuvpayments.app.features.assistant.AssistantScreen
import org.stuvvion.stuvpayments.app.features.assistant.describe
import org.stuvvion.stuvpayments.app.features.payments.ChargeFilter

@OptIn(ExperimentalTestApi::class)
class AssistantTest {
    @Test fun aQuestionShowsWhatWasSearchedTheTotalAndTheCharges() {
        val replies = mapOf(
            "/api/v1/ai/tokens" to """{"available":12500,"packages":[{"tokens":1000000,"amountCents":500}],"entries":[{"kind":"USAGE","tokens":-1250,"at":"2026-12-23T15:00:00Z","operation":"ASK"}]}""",
            "/api/v1/ai/questions" to """{"understood":true,"filter":{"status":"PENDING","minDaysOverdue":31,"order":"OLDEST_DUE"},"count":2,"totalCents":31500,"items":[{"id":"1","reference":"F-1","payerName":"Luz Paz","concept":"Pensión","amountCents":11500,"dueDate":"2026-11-01","status":"PENDING"}]}""",
        )
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { x -> val b = replies.getValue(x.requestURI.path).encodeToByteArray(); x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) } }
            start()
        }
        try {
            runComposeUiTest {
                val url = "http://127.0.0.1:${server.address.port}"
                val api = AppContainer(EnvironmentConfig(AppEnvironment.DEV, url, url), InMemorySecureStorage()).payments
                setContent { MaterialTheme { AssistantScreen(api, true) {} } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                see("12.500 disponibles"); see("1.000.000 por $5.00"); see("-1.250")
                onNode(hasSetTextAction()).performTextInput("¿quién me debe más de un mes?")
                onNodeWithText("Preguntar").performClick()
                see("Busqué: estado pendiente, vencidos hace 31 días o más"); see("$315.00 en 2 cobros"); see("Luz Paz"); see("Se muestran los primeros 1")
            }
        } finally { server.stop(0) }
    }

    @Test fun theFilterIsReadable() {
        assertEquals("Busqué: todos los cobros", describe(ChargeFilter()))
        assertEquals("Busqué: vencen del 2026-12-01 al 2026-12-07, pagados el 2026-12-23, hasta $10.00", describe(ChargeFilter(dueFrom = "2026-12-01", dueTo = "2026-12-07", paidFrom = "2026-12-23", paidTo = "2026-12-23", maxCents = 1000)))
    }
}

class ReminderDaysTest {
    @Test fun daysAreParsedAndMistakesRejected() {
        assertEquals(listOf(-3, 0, 7), org.stuvvion.stuvpayments.app.features.settings.parseDays("-3, 0 ,+7"))
        for (bad in listOf("", "tres", "1;2", "1.5")) assertEquals(null, org.stuvvion.stuvpayments.app.features.settings.parseDays(bad), bad)
    }
}
