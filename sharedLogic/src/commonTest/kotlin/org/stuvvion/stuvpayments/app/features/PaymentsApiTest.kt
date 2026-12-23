package org.stuvvion.stuvpayments.app.features

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvpayments.app.core.http.ApiError
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.mockClient
import org.stuvvion.stuvpayments.app.features.payments.NewObligation
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.features.payments.parseCents

class PaymentsApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test fun amountsNeverGoThroughFloatingPoint() {
        assertEquals(listOf(11_500L, 11_550L, 11_550L, 1L, 29L), listOf("115", "115,5", "115.50", "0,01", "0.29").map(::parseCents))
        for (bad in listOf("", "0", "-5", "1.005", "1,000.50", "abc", "99999999")) assertEquals(null, parseCents(bad), bad)
        assertEquals(listOf("$115.00", "$0.05", "-$1.20"), listOf(11_500L, 5L, -120L).map(::formatCents))
    }

    @Test fun createSendsTheIdempotencyKey() = runTest {
        val sent = mutableListOf<String?>()
        val api = PaymentsApi(mockClient { sent += it.headers["Idempotency-Key"]; respond("""{"code":"conflict","message":"reference already exists"}""", HttpStatusCode.Conflict, json) }, "https://m")
        val e = assertIs<ApiResult.Failure>(api.create("k-1", NewObligation("R", "Ana", "a@a.ec", "c", 100, 15.0))).error
        assertEquals("Ya existe un cobro con esa referencia", assertIs<ApiError.Conflict>(e).message)
        assertEquals(listOf<String?>("k-1"), sent)
        assertNotEquals(PaymentsApi.newKey(), PaymentsApi.newKey())
    }

    @Test fun outsideTheScheduleIsExplained() = runTest {
        val api = PaymentsApi(mockClient { respond("""{"code":"outside_schedule","message":"x"}""", HttpStatusCode.Forbidden, json) }, "https://m")
        assertEquals(ApiError.OutsideSchedule, assertIs<ApiResult.Failure>(api.summary()).error)
    }

    @Test fun runningOutOfTokensIsExplained() = runTest {
        val api = PaymentsApi(mockClient { respond("""{"code":"insufficient_tokens","message":"x"}""", HttpStatusCode.PaymentRequired, json) }, "https://m")
        assertEquals(ApiError.InsufficientTokens, assertIs<ApiResult.Failure>(api.ask("¿quién me debe?")).error)
    }
}
