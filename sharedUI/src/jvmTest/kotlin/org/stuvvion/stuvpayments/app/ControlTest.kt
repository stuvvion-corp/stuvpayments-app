package org.stuvvion.stuvpayments.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performScrollTo
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.sun.net.httpserver.HttpServer
import org.stuvvion.stuvpayments.app.features.disbursements.DisbursementsScreen
import org.stuvvion.stuvpayments.app.features.partner.PartnerScreen
import org.stuvvion.stuvpayments.app.features.points.PointsScreen
import org.stuvvion.stuvpayments.app.features.remittance.RemittanceScreen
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
import org.stuvvion.stuvpayments.app.features.claims.ClaimsScreen
import org.stuvvion.stuvpayments.app.features.control.AlertsScreen
import org.stuvvion.stuvpayments.app.features.control.ApiKeysScreen
import org.stuvvion.stuvpayments.app.features.control.AvailabilitySection
import org.stuvvion.stuvpayments.app.features.control.PersonalDataScreen
import org.stuvvion.stuvpayments.app.features.control.auditLabel
import org.stuvvion.stuvpayments.app.features.control.parseDates
import org.stuvvion.stuvpayments.app.features.invoicing.InvoicesScreen
import org.stuvvion.stuvpayments.app.features.payments.IncidentsScreen
import org.stuvvion.stuvpayments.app.features.payments.NewObligationScreen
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
            setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = false, canWrite = true, canCollect = true) } }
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
                setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = true, canWrite = true, canCollect = true) } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                see("CI-1"); onNodeWithText("Devolver").performClick()
                see("a la tarjeta con la que se pagó"); assertTrue(sent.none { "refund" in it })
                onAllNodesWithText("Devolver")[1].performClick()
                see("Se confirmará cuando la pasarela avise"); assertEquals(1, sent.count { "refund" in it })
            }
            runComposeUiTest {
                setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = false, canWrite = true, canCollect = true) } }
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
            for (hidden in listOf("Nuevo cobro", "Asistente", "Integraciones", "Conexiones")) assertEquals(0, onAllNodesWithText(hidden).fetchSemanticsNodes().size, hidden)
            onNodeWithText("Bitácora").performClick()
            waitUntil("fila", 10_000) { onAllNodesWithText("200.1.2.3", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Devolver pago").assertExists(); onNodeWithText("Sin permiso").assertExists()
        }
    }

    @Test fun aStoppedInvoiceAsksForTheMissingData() = withServer(mapOf("/api/v1/obligations/1" to detail("PAID", ""),
        "/api/v1/obligations/1/invoice" to """{"obligationId":"1","reference":"F-1","payerName":"Luz Paz","amountCents":11500,"status":"NEEDS_DATA"}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = false, canWrite = true, canCollect = false) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Faltan datos"); onAllNodesWithText("Datos de la factura")[0].performClick()
            see("Número de identificación"); onNodeWithText("Guardar").assertIsNotEnabled()
            onNodeWithText("Número de identificación").performTextInput("1710034065"); onNodeWithText("Guardar").performClick()
            waitUntil("envío", 10_000) { sent.any { it == """PUT /api/v1/obligations/1/buyer {"idType":"CEDULA","idNumber":"1710034065","name":"Luz Paz"}""" } }
        }
    }

    @Test fun aStoppedCreditNoteOffersOnlyWhatCanBeDone() {
        fun invoice(status: String) = """{"obligationId":"1","reference":"F-1","payerName":"Luz Paz","amountCents":11500,"status":"AUTHORIZED","refunded":true,"needsCreditNote":true,"creditNoteStatus":"$status","creditNoteError":"número"}"""
        fun show(status: String, title: String, test: ComposeUiTest.() -> Unit) = withServer(mapOf("/api/v1/obligations/1" to detail("REFUNDED", ""), "/api/v1/obligations/1/invoice" to invoice(status))) { app ->
            runComposeUiTest {
                setContent { MaterialTheme { ObligationDetailScreen(app.payments, "1", isOwner = true, canWrite = true, canCollect = true) } }
                waitUntil(title, 10_000) { onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty() }
                test()
            }
        }
        show("NOT_ALLOWED", "No admite nota de crédito") { onAllNodesWithText("Emitir otra vez").assertCountEquals(0); onNodeWithText("Anotar cómo se resolvió").assertExists() }
        show("REJECTED", "Nota de crédito rechazada") {
            onNodeWithText("Emitir otra vez").performClick()
            waitUntil("envío", 10_000) { sent.any { it == "POST /api/v1/obligations/1/invoice/credit-note/retry" } }
        }
    }

    @Test fun erasingDataShowsTheConsequencesAndMustBeConfirmed() {
        val summary = """{"erased":1,"retained":2,"pending":0,"retainedUntil":"2033-12-23"}"""
        withServer(mapOf("/api/v1/personal-data/preview" to summary, "/api/v1/personal-data/erasures" to summary)) { app ->
            runComposeUiTest {
                setContent { MaterialTheme { PersonalDataScreen(app.payments) } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Correo o número de identificación").performTextInput("luz@x.ec"); onNodeWithText("Buscar").performClick()
                see("2 cobros con pagos"); onNodeWithText("Eliminar datos").performClick()
                see("No se puede deshacer"); assertTrue(sent.none { "erasures" in it }); onNodeWithText("Eliminar").performClick()
                see("Datos eliminados"); assertEquals(1, sent.count { it == """POST /api/v1/personal-data/erasures {"identifier":"luz@x.ec"}""" })
            }
        }
    }

    @Test fun aConfirmationThatWasNotSentCanBeSentAgain() = withServer(mapOf("/api/v1/incidents" to "[]", "/api/v1/receipts/r1/retry" to "",
        "/api/v1/receipts/failed" to """[{"id":"r1","obligationId":"1","refund":false,"reference":"F-1","payerName":"Luz Paz","payerEmail":"luz@x.ec","amountCents":11500,"at":"2026-12-23T15:00:00Z"}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { IncidentsScreen(app.payments, isOwner = true, canWrite = true, onOpen = {}) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Confirmaciones de pago sin enviar"); onNodeWithText("Reenviar").performClick()
            see("En camino a luz@x.ec"); assertEquals(1, sent.count { it == "POST /api/v1/receipts/r1/retry" })
        }
    }

    @Test fun thePrivacyNoticeIsSaved() = withServer(mapOf("/api/v1/privacy-notice" to """{"url":""}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { PersonalDataScreen(app.payments) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Dirección de tu aviso"); onNodeWithText("Dirección de tu aviso").performTextInput("https://andes.ec/p"); onNodeWithText("Guardar").performClick()
            see("Aviso guardado"); assertEquals(1, sent.count { it == """PUT /api/v1/privacy-notice {"url":"https://andes.ec/p"}""" })
        }
    }

    @Test fun aFixedQrIsCreatedAndShown() = withServer(mapOf("/api/v1/collection-points" to """[{"id":"p1","code":"CAJA1","name":"Caja principal","branch":"Matriz","register":"1","concept":"Consumo","vatPercent":15.0,"active":true,"url":"https://pay.stuvvion.com/q/abc"}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { PointsScreen(app.payments, isOwner = true) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Valor libre"); onNodeWithText("Ver QR").performClick()
            see("Copiar enlace"); onNodeWithContentDescription("Código QR").assertExists()
        }
    }

    @Test fun aSimulatedTransferSaysSoAndCanBeRefreshed() = withServer(mapOf("/api/v1/remittances/t1/refresh" to "",
        "/api/v1/remittances" to """[{"id":"t1","status":"SENT","beneficiary":{"id":"b1","name":"Luz Paz","country":"ES","method":"CASH_PICKUP","document":"4065"},"quote":{"id":"q1","direction":"SEND","amountCents":10000,"feeCents":0,"currency":"USD","rate":1.0,"receiveAmount":100.0,"expiresAt":"2026-12-24T15:00:00Z"},"createdAt":"2026-12-24T15:00:00Z","events":[{"status":"SENT","at":"2026-12-24T15:00:00Z"}]}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { RemittanceScreen(app.payments, simulated = true) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("SIMULACIÓN"); see("Luz Paz"); onNodeWithText("Actualizar").performClick()
            waitUntil("envío", 10_000) { sent.any { it.startsWith("POST /api/v1/remittances/t1/refresh") } }
        }
    }

    @Test fun aPaymentOrderIsApproved() {
        val batch = """{"id":"b1","name":"Enero","status":"DRAFT","count":1,"totalCents":1250,"createdAt":"2026-12-24T15:00:00Z"}"""
        withServer(mapOf("/api/v1/disbursements" to "[$batch]", "/api/v1/disbursements/settings" to """{"selfApproval":false}""", "/api/v1/disbursements/b1/approve" to batch,
            "/api/v1/disbursements/b1" to """{"batch":$batch,"items":[{"line":2,"name":"Leo","document":"5675","bank":"Banco A","accountType":"AHORROS","account":"2233","amountCents":1250,"concept":"Factura","status":"PENDING"}]}""")) { app ->
            runComposeUiTest {
                setContent { MaterialTheme { DisbursementsScreen(app.payments, isOwner = true) } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                see("Por aprobar"); onNodeWithText("Enero", substring = true).performClick()
                see("Banco A"); onNodeWithText("Aprobar").performClick()
                see("Son 1 pagos"); onAllNodesWithText("Aprobar")[1].performClick()
                waitUntil("envío", 10_000) { sent.any { it.startsWith("POST /api/v1/disbursements/b1/approve") } }
            }
        }
    }

    @Test fun aMerchantJoinsItsPartner() = withServer(mapOf("/api/v1/partner" to """{"isPartner":false}""", "/api/v1/partner-link" to """{"isPartner":false,"partnerName":"Red Sur","linkedAt":"2026-12-24T15:00:00Z"}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { PartnerScreen(app.payments) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Código del socio"); onNodeWithText("Código del socio").performTextInput("abc123"); onNodeWithText("Unirme").performClick()
            waitUntil("envío", 10_000) { sent.any { it == """POST /api/v1/partner-link {"code":"abc123"}""" } }
        }
    }

    @Test fun aPartnerNotesTheCommissionOfAMerchant() = withServer(mapOf("/api/v1/partner" to """{"isPartner":true}""",
        "/api/v1/partner/merchants" to """[{"id":"m1","label":"Colegio","name":"Andes","paidCount":1,"paidCents":700,"pendingCount":0,"pendingCents":0}]""",
        "/api/v1/partner/merchants/m1/commission" to "")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { PartnerScreen(app.payments) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("Colegio"); onNodeWithText("Mes (AAAA-MM)").performScrollTo().performTextInput("2026-11"); onNodeWithText("Ver").assertIsDisplayed().performClick()
            see("Cobrado en 2026-11")
            see("Colegio"); onNodeWithText("Comisión").performScrollTo().performClick()
            see("Porcentaje (0 a 50)"); onNodeWithText("Porcentaje (0 a 50)").performTextClearance(); onNodeWithText("Porcentaje (0 a 50)").performTextInput("1,5")
            onNodeWithText("Guardar").performClick()
            waitUntil("envío", 10_000) { sent.any { it == """PUT /api/v1/partner/merchants/m1/commission {"bps":150}""" } }
        }
    }

    @Test fun theSecretOfTheNoticesIsShownOnce() = withServer(mapOf("/api/v1/webhook" to """{"url":"https://sistema.gob.ec/a","secret":"whsec_1"}""",
        "/api/v1/webhook/deliveries" to """[{"id":"d1","type":"charge.paid","createdAt":"2026-12-23T15:00:00Z","attempts":9,"lastStatus":500,"pending":false}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { ApiKeysScreen(app.payments) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("tu sistema respondió 500"); see("Reenviar"); onNodeWithText("Reenviar").performClick(); waitUntil("reenvío", 10_000) { sent.any { it == "POST /api/v1/webhook/deliveries/d1/retry" } }
            onNodeWithText("Cambiar dirección").performClick(); onNodeWithText("Guardar").performClick()
            see("whsec_1"); onNodeWithText("Copiar y cerrar").performClick()
            waitUntil("cerrado", 10_000) { onAllNodesWithText("whsec_1", substring = true).fetchSemanticsNodes().isEmpty() }
        }
    }

    private val claim = """{"id":"c1","number":"R-000007","obligationId":"1","kind":"DUPLICATE","claimant":"Luz Paz","contact":"0991234567","description":"Pagué dos veces","happenedOn":"2026-12-01","request":"Devuélvanme uno","fromPayer":true,"createdAt":"2026-12-02T15:00:00Z","dueOn":"2026-12-17","overdue":true"""

    @Test fun aLateClaimIsAnsweredAndTellsIfTheMailWasSent() = withServer(mapOf("/api/v1/claims" to "[$claim}]", "/api/v1/claims/summary" to """{"open":1,"overdue":1,"received":4,"answered":3,"onTimePercent":67,"averageHours":50.5}""",
        "/api/v1/claims/c1/answer" to claim + ""","answer":"Ya devolvimos uno","answeredAt":"2026-12-23T15:00:00Z","emailed":false}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { ClaimsScreen(app.payments, isOwner = false, canWrite = true, onOpen = {}) } }
            fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
            see("1 fuera de plazo"); see("67 % a tiempo, 2 días"); see("Venció 2026-12-17"); onAllNodesWithText("Plazo de respuesta").assertCountEquals(0)
            onNodeWithText("R-000007", substring = true).performClick(); see("Devuélvanme uno"); onNodeWithText("Responder").assertIsNotEnabled()
            onNodeWithText("Respuesta").performTextInput("Ya devolvimos uno"); onNodeWithText("Responder").performClick()
            see("avisa a la persona (0991234567)"); assertEquals(1, sent.count { it == """POST /api/v1/claims/c1/answer {"text":"Ya devolvimos uno"}""" })
        }
    }

    @Test fun whoOnlyReadsCanSeeAClaimButNotAnswerIt() = withServer(mapOf("/api/v1/claims" to "[$claim}]")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { ClaimsScreen(app.payments, isOwner = false, canWrite = false, onOpen = {}) } }
            waitUntil("fila", 10_000) { onAllNodesWithText("R-000007", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("R-000007", substring = true).performClick()
            waitUntil("detalle", 10_000) { onAllNodesWithText("Cerrar").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Responder").assertCountEquals(0)
        }
    }

    @Test fun theOwnerClosesAnAlertWithANote() {
        val alerts = """[{"id":"a1","kind":"REFUNDS","who":"ana@x.ec","day":"2026-12-23","count":6,"createdAt":"2026-12-23T15:00:00Z"}]"""
        withServer(mapOf("/api/v1/alerts" to alerts, "/api/v1/alert-settings" to """{"email":"","available":false}""")) { app ->
            runComposeUiTest {
                setContent { MaterialTheme { AlertsScreen(app.payments, isOwner = true) } }
                fun see(text: String) = waitUntil(text, 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
                see("Devolvió 6 pagos"); see("aún no tiene correo configurado"); onNodeWithText("Revisar").performClick()
                see("devolvió 6 pagos el 2026-12-23"); onNodeWithText("Marcar como revisada").assertIsNotEnabled()
                onNodeWithText("Qué encontraste").performTextInput("Feria cancelada"); onNodeWithText("Marcar como revisada").performClick()
                waitUntil("envío", 10_000) { sent.any { it == """POST /api/v1/alerts/a1/review {"note":"Feria cancelada"}""" } }
            }
        }
    }

    @Test fun theAvailabilityOfEachMonthIsShown() = withServer(mapOf("/api/v1/availability" to """[{"month":"2026-12","percent":99.913,"downSeconds":1920,"outages":[{"from":"2026-12-20T15:00:00Z","to":"2026-12-20T15:32:00Z"}]}]""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { AvailabilitySection(app.payments) } }
            waitUntil("mes", 10_000) { onAllNodesWithText("99.913 %").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("1 interrupción, 32 min en total. Última: 2026-12-20 10:00").assertExists()
        }
    }

    @Test fun theIdentificationIsAskedWhenTheOrganizationRequiresIt() = withServer(mapOf("/api/v1/charge-settings" to """{"requireBuyer":true}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { NewObligationScreen(app.payments, onCreated = {}) } }
            waitUntil("campo", 10_000) { onAllNodesWithText("Número de identificación").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Factura con datos del cliente").assertCountEquals(0)
        }
    }

    @Test fun theOwnerCanRequireTheIdentification() = withServer(mapOf("/api/v1/charge-settings" to """{"requireBuyer":false}""")) { app ->
        runComposeUiTest {
            setContent { MaterialTheme { InvoicesScreen(app.payments, isOwner = true, onOpen = {}) } }
            waitUntil("opción", 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
            onNode(isToggleable()).performClick()
            waitUntil("envío", 10_000) { sent.any { it == """PUT /api/v1/charge-settings {"requireBuyer":true}""" } }
        }
    }

    @Test fun textsAndDates() {
        assertEquals("Quitar horario", auditLabel("DELETE /api/v1/access/schedules"))
        assertEquals("PUT /api/v1/nuevo", auditLabel("PUT /api/v1/nuevo"))
        assertEquals(listOf("2027-01-01", "2027-02-08"), parseDates("2027-01-01, 2027-02-08,")); assertEquals(null, parseDates("1/1/2027"))
    }
}
