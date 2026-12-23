package org.stuvvion.stuvpayments.app.features.payments

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.contentType
import org.stuvvion.stuvpayments.app.core.auth.b64url
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.callApi
import org.stuvvion.stuvpayments.app.core.platform.secureRandomBytes

/** Cliente de la API de stuvpayments. Los miembros de la organización los da Management, con el mismo token. */
class PaymentsApi(private val http: HttpClient, private val managementUrl: String) {
    suspend fun summary(): ApiResult<Summary> = http.callApi { get("api/v1/summary") }

    suspend fun obligations(status: String?, before: String? = null, limit: Int = 50): ApiResult<List<Obligation>> = http.callApi {
        get("api/v1/obligations") { parameter("status", status); parameter("before", before); parameter("limit", limit) }
    }

    suspend fun obligation(id: String): ApiResult<ObligationDetail> = http.callApi { get("api/v1/obligations/$id") }

    /** [key] debe repetirse si se reintenta el mismo formulario: así un doble clic o un corte de red no crea dos cobros. */
    suspend fun create(key: String, body: NewObligation): ApiResult<Obligation> = http.callApi {
        post("api/v1/obligations") { header("Idempotency-Key", key); contentType(ContentType.Application.Json); setBody(body) }
    }

    suspend fun cancel(id: String): ApiResult<Obligation> = http.callApi { post("api/v1/obligations/$id/cancel") }

    suspend fun recordPayment(id: String, body: DirectPayment): ApiResult<Payment> = http.callApi {
        post("api/v1/obligations/$id/payments") { contentType(ContentType.Application.Json); setBody(body) }
    }
    /** Espera más que el límite del servidor con Nuvei (20 s). */
    suspend fun refund(paymentId: String): ApiResult<Payment> = http.callApi { post("api/v1/payments/$paymentId/refund") { timeout { requestTimeoutMillis = 40_000; socketTimeoutMillis = 40_000 } } }

    suspend fun calendar(): ApiResult<CollectionCalendar> = http.callApi { get("api/v1/collection-calendar") }
    suspend fun saveCalendar(body: CollectionCalendar): ApiResult<CollectionCalendar> = http.callApi { put("api/v1/collection-calendar") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun daily(from: String, to: String): ApiResult<List<DailyClose>> = http.callApi { get("api/v1/reports/daily") { parameter("from", from); parameter("to", to) } }
    /** [name]: "payments.csv", "daily.csv" o "audit.csv". */
    suspend fun report(name: String, from: String, to: String): ApiResult<ByteArray> = http.callApi {
        get("api/v1/reports/$name") { parameter("from", from); parameter("to", to); timeout { requestTimeoutMillis = 120_000; socketTimeoutMillis = 60_000 } }
    }
    suspend fun audit(before: Long? = null, limit: Int = 50): ApiResult<List<AuditEvent>> = http.callApi { get("api/v1/audit") { parameter("before", before); parameter("limit", limit) } }

    suspend fun apiKeys(): ApiResult<List<ApiKey>> = http.callApi { get("api/v1/api-keys") }
    suspend fun createApiKey(name: String): ApiResult<ApiKey> = http.callApi { post("api/v1/api-keys") { contentType(ContentType.Application.Json); setBody(ApiKeyRequest(name)) } }
    suspend fun revokeApiKey(id: String): ApiResult<Unit> = http.callApi { delete("api/v1/api-keys/$id") }

    suspend fun readOnlyMembers(): ApiResult<List<String>> = http.callApi { get("api/v1/access/read-only") }
    suspend fun setReadOnly(userId: String, readOnly: Boolean): ApiResult<Unit> = http.callApi { put("api/v1/access/read-only/$userId") { contentType(ContentType.Application.Json); setBody(ReadOnlyFlag(readOnly)) } }

    suspend fun nuveiAccount(): ApiResult<NuveiAccount> = http.callApi { get("api/v1/nuvei-account") }
    suspend fun saveNuveiAccount(body: NuveiAccountRequest): ApiResult<NuveiAccount> = http.callApi { put("api/v1/nuvei-account") { contentType(ContentType.Application.Json); setBody(body) } }

    suspend fun incidents(): ApiResult<List<Incident>> = http.callApi { get("api/v1/incidents") }
    suspend fun resolve(id: String, resolution: String): ApiResult<Unit> = http.callApi {
        post("api/v1/incidents/$id/resolve") { contentType(ContentType.Application.Json); setBody(Resolution(resolution)) }
    }

    suspend fun importSettlement(csv: ByteArray): ApiResult<SettlementReport> = http.callApi { post("api/v1/settlements") { setBody(ByteArrayContent(csv, ContentType.parse("text/csv; charset=utf-8"))) } }

    suspend fun statement(obligationId: String): ApiResult<Statement> = http.callApi { get("api/v1/obligations/$obligationId/signatures/statement") }
    suspend fun signatures(obligationId: String): ApiResult<List<Signature>> = http.callApi { get("api/v1/obligations/$obligationId/signatures") }
    suspend fun sign(obligationId: String, body: SignatureRequest): ApiResult<Signature> = http.callApi {
        post("api/v1/obligations/$obligationId/signatures") { contentType(ContentType.Application.Json); setBody(body) }
    }

    suspend fun tokens(): ApiResult<TokenStatus> = http.callApi { get("api/v1/ai/tokens") }
    suspend fun buyTokens(key: String, tokens: Long): ApiResult<Purchase> = http.callApi {
        post("api/v1/ai/tokens/purchases") { header("Idempotency-Key", key); contentType(ContentType.Application.Json); setBody(PurchaseRequest(tokens)) }
    }
    suspend fun explainIncident(id: String): ApiResult<AiText> = http.callApi { post("api/v1/ai/incidents/$id/explanation") { aiTimeout() } }
    suspend fun draftReminder(obligationId: String, firm: Boolean): ApiResult<AiText> = http.callApi {
        post("api/v1/ai/obligations/$obligationId/reminder") { aiTimeout(); contentType(ContentType.Application.Json); setBody(ReminderRequest(if (firm) "FIRM" else "FRIENDLY")) }
    }
    suspend fun ask(question: String): ApiResult<Answer> = http.callApi { post("api/v1/ai/questions") { aiTimeout(); contentType(ContentType.Application.Json); setBody(Question(question)) } }

    /** Más que el límite del servidor (40 s): si la app cortara antes, los tokens se gastarían sin mostrar la respuesta. */
    private fun HttpRequestBuilder.aiTimeout() = timeout { requestTimeoutMillis = 50_000; socketTimeoutMillis = 50_000 }

    suspend fun reminderRule(): ApiResult<ReminderRule> = http.callApi { get("api/v1/reminder-rule") }
    suspend fun saveReminderRule(body: ReminderRule): ApiResult<ReminderRule> = http.callApi { put("api/v1/reminder-rule") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun reminders(obligationId: String): ApiResult<List<Reminder>> = http.callApi { get("api/v1/obligations/$obligationId/reminders") }
    suspend fun sendReminder(obligationId: String, text: String): ApiResult<Reminder> = http.callApi {
        post("api/v1/obligations/$obligationId/reminders") { contentType(ContentType.Application.Json); setBody(ReminderText(text)) }
    }

    suspend fun myAccess(): ApiResult<MyAccess> = http.callApi { get("api/v1/access/me") }
    suspend fun schedules(): ApiResult<List<AccessSchedule>> = http.callApi { get("api/v1/access/schedules") }
    suspend fun saveSchedule(body: AccessSchedule): ApiResult<AccessSchedule> = http.callApi { put("api/v1/access/schedules") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun removeSchedule(userId: String?): ApiResult<Unit> = http.callApi { delete("api/v1/access/schedules") { parameter("userId", userId) } }
    suspend fun members(): ApiResult<List<Member>> = http.callApi { get("$managementUrl/api/v1/tenant/members") }

    companion object { fun newKey(): String = b64url(secureRandomBytes(18)) }
}

/** "115", "115.5" o "115,50" a centavos; null si no es un importe válido mayor que cero. */
fun parseCents(text: String): Long? {
    val m = Regex("^(\\d{1,7})(?:[.,](\\d{1,2}))?$").matchEntire(text.trim()) ?: return null
    return (m.groupValues[1].toLong() * 100 + m.groupValues[2].padEnd(2, '0').toLong()).takeIf { it > 0 }
}

fun formatCents(cents: Long): String {
    val a = if (cents < 0) -cents else cents
    return "${if (cents < 0) "-" else ""}$${a / 100}.${(a % 100).toString().padStart(2, '0')}"
}
