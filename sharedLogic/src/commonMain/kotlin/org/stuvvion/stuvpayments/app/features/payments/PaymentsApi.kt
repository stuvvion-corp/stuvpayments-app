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

    suspend fun correctPayer(id: String, name: String, email: String): ApiResult<Obligation> = http.callApi {
        put("api/v1/obligations/$id/payer") { contentType(ContentType.Application.Json); setBody(PayerCorrection(name, email)) }
    }

    suspend fun points(): ApiResult<List<CollectionPoint>> = http.callApi { get("api/v1/collection-points") }
    suspend fun createPoint(body: PointRequest): ApiResult<CollectionPoint> = http.callApi { post("api/v1/collection-points") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun updatePoint(id: String, body: PointRequest): ApiResult<CollectionPoint> = http.callApi { put("api/v1/collection-points/$id") { contentType(ContentType.Application.Json); setBody(body) } }

    suspend fun remittanceStatus(): ApiResult<RemittanceStatus> = http.callApi { get("api/v1/remittances/status") }
    suspend fun beneficiaries(): ApiResult<List<Beneficiary>> = http.callApi { get("api/v1/remittances/beneficiaries") }
    suspend fun addBeneficiary(body: BeneficiaryRequest): ApiResult<Beneficiary> = http.callApi { post("api/v1/remittances/beneficiaries") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun quote(body: QuoteRequest): ApiResult<RemittanceQuote> = http.callApi { post("api/v1/remittances/quotes") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun sendRemittance(quoteId: String): ApiResult<Transfer> = http.callApi { post("api/v1/remittances") { contentType(ContentType.Application.Json); setBody(SendRemittance(quoteId)) } }
    suspend fun transfers(): ApiResult<List<Transfer>> = http.callApi { get("api/v1/remittances") }
    suspend fun refreshTransfer(id: String): ApiResult<Transfer> = http.callApi { post("api/v1/remittances/$id/refresh") }
    suspend fun cancelTransfer(id: String): ApiResult<Transfer> = http.callApi { post("api/v1/remittances/$id/cancel") }

    suspend fun importCharges(csv: ByteArray): ApiResult<ImportResult> = http.callApi {
        post("api/v1/obligations/import") { timeout { requestTimeoutMillis = 120_000; socketTimeoutMillis = 120_000 }; setBody(ByteArrayContent(csv, ContentType.parse("text/csv; charset=utf-8"))) }
    }

    suspend fun batches(): ApiResult<List<Batch>> = http.callApi { get("api/v1/disbursements") }
    suspend fun batch(id: String): ApiResult<BatchDetail> = http.callApi { get("api/v1/disbursements/$id") }
    suspend fun createBatch(name: String, csv: ByteArray): ApiResult<Batch> = http.callApi {
        post("api/v1/disbursements") { parameter("name", name); setBody(ByteArrayContent(csv, ContentType.parse("text/csv; charset=utf-8"))) }
    }
    suspend fun approveBatch(id: String): ApiResult<Batch> = http.callApi { post("api/v1/disbursements/$id/approve") }
    suspend fun cancelBatch(id: String): ApiResult<Batch> = http.callApi { post("api/v1/disbursements/$id/cancel") }
    /** [again]: descargar de nuevo una orden ya descargada. */
    suspend fun exportBatch(id: String, again: Boolean = false): ApiResult<ByteArray> = http.callApi { post("api/v1/disbursements/$id/export?again=$again") }
    suspend fun disbursementSettings(): ApiResult<DisbursementSettings> = http.callApi { get("api/v1/disbursements/settings") }
    suspend fun saveDisbursementSettings(selfApproval: Boolean): ApiResult<DisbursementSettings> = http.callApi { put("api/v1/disbursements/settings") { contentType(ContentType.Application.Json); setBody(DisbursementSettings(selfApproval)) } }
    suspend fun batchPaid(id: String, reference: String): ApiResult<Batch> = http.callApi { post("api/v1/disbursements/$id/paid") { contentType(ContentType.Application.Json); setBody(PaidRequest(reference)) } }
    suspend fun rejectPayout(id: String, line: Int, reason: String): ApiResult<Unit> = http.callApi { post("api/v1/disbursements/$id/items/$line/reject") { contentType(ContentType.Application.Json); setBody(RejectRequest(reason)) } }

    suspend fun partner(): ApiResult<PartnerStatus> = http.callApi { get("api/v1/partner") }
    suspend fun saveBrand(body: BrandRequest): ApiResult<PartnerBrand> = http.callApi { put("api/v1/partner/brand") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun saveLogo(png: ByteArray): ApiResult<Unit> = http.callApi { put("api/v1/partner/logo") { setBody(ByteArrayContent(png, ContentType.Image.PNG)) } }
    suspend fun removeLogo(): ApiResult<Unit> = http.callApi { delete("api/v1/partner/logo") }
    suspend fun invite(label: String): ApiResult<Invite> = http.callApi { post("api/v1/partner/invites") { contentType(ContentType.Application.Json); setBody(InviteRequest(label)) } }
    suspend fun merchants(month: String? = null): ApiResult<List<Merchant>> = http.callApi { get("api/v1/partner/merchants" + month?.let { "?month=$it" }.orEmpty()) }
    suspend fun saveCommission(id: String, bps: Int): ApiResult<Unit> = http.callApi { put("api/v1/partner/merchants/$id/commission") { contentType(ContentType.Application.Json); setBody(CommissionRequest(bps)) } }
    /** Imagen pública del socio; [path] viene de [partner]. */
    suspend fun partnerLogo(path: String): ApiResult<ByteArray> = http.callApi { get(path.removePrefix("/")) }
    suspend fun removeMerchant(id: String): ApiResult<Unit> = http.callApi { delete("api/v1/partner/merchants/$id") }
    suspend fun joinPartner(code: String): ApiResult<PartnerStatus> = http.callApi { post("api/v1/partner-link") { contentType(ContentType.Application.Json); setBody(JoinRequest(code)) } }
    suspend fun leavePartner(): ApiResult<Unit> = http.callApi { delete("api/v1/partner-link") }

    suspend fun chargeSettings(): ApiResult<ChargeSettings> = http.callApi { get("api/v1/charge-settings") }
    suspend fun saveChargeSettings(requireBuyer: Boolean): ApiResult<ChargeSettings> = http.callApi { put("api/v1/charge-settings") { contentType(ContentType.Application.Json); setBody(ChargeSettings(requireBuyer)) } }

    suspend fun cancel(id: String): ApiResult<Obligation> = http.callApi { post("api/v1/obligations/$id/cancel") }

    suspend fun recordPayment(id: String, body: DirectPayment): ApiResult<Payment> = http.callApi {
        post("api/v1/obligations/$id/payments") { contentType(ContentType.Application.Json); setBody(body) }
    }
    /** Espera más que el límite del servidor con la pasarela (20 s). */
    suspend fun refund(paymentId: String): ApiResult<Payment> = http.callApi { post("api/v1/payments/$paymentId/refund") { timeout { requestTimeoutMillis = 40_000; socketTimeoutMillis = 40_000 } } }

    suspend fun calendar(): ApiResult<CollectionCalendar> = http.callApi { get("api/v1/collection-calendar") }
    suspend fun saveCalendar(body: CollectionCalendar): ApiResult<CollectionCalendar> = http.callApi { put("api/v1/collection-calendar") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun daily(from: String, to: String): ApiResult<List<DailyClose>> = http.callApi { get("api/v1/reports/daily") { parameter("from", from); parameter("to", to) } }
    /** [name]: "payments.csv", "daily.csv", "claims.csv" o "audit.csv". */
    suspend fun report(name: String, from: String, to: String): ApiResult<ByteArray> = http.callApi {
        get("api/v1/reports/$name") { parameter("from", from); parameter("to", to); timeout { requestTimeoutMillis = 120_000; socketTimeoutMillis = 60_000 } }
    }
    suspend fun audit(before: Long? = null, limit: Int = 50): ApiResult<List<AuditEvent>> = http.callApi { get("api/v1/audit") { parameter("before", before); parameter("limit", limit) } }

    suspend fun apiKeys(): ApiResult<List<ApiKey>> = http.callApi { get("api/v1/api-keys") }
    suspend fun createApiKey(name: String, canRecordPayments: Boolean): ApiResult<ApiKey> = http.callApi { post("api/v1/api-keys") { contentType(ContentType.Application.Json); setBody(ApiKeyRequest(name, canRecordPayments)) } }
    suspend fun revokeApiKey(id: String): ApiResult<Unit> = http.callApi { delete("api/v1/api-keys/$id") }

    suspend fun readOnlyMembers(): ApiResult<List<String>> = http.callApi { get("api/v1/access/read-only") }
    suspend fun setReadOnly(userId: String, readOnly: Boolean): ApiResult<Unit> = http.callApi { put("api/v1/access/read-only/$userId") { contentType(ContentType.Application.Json); setBody(ReadOnlyFlag(readOnly)) } }

    suspend fun cashiers(): ApiResult<List<String>> = http.callApi { get("api/v1/access/cashiers") }
    suspend fun setCashier(userId: String, allowed: Boolean): ApiResult<Unit> = http.callApi { put("api/v1/access/cashiers/$userId") { contentType(ContentType.Application.Json); setBody(CashierFlag(allowed)) } }

    suspend fun invoicingSettings(): ApiResult<InvoicingSettings> = http.callApi { get("api/v1/invoicing-settings") }
    suspend fun emissionPoints(): ApiResult<List<EmissionPoint>> = http.callApi { get("api/v1/invoicing-settings/emission-points") }
    suspend fun saveInvoicingSettings(body: InvoicingSettingsRequest): ApiResult<InvoicingSettings> = http.callApi { put("api/v1/invoicing-settings") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun invoicesToReview(): ApiResult<List<Invoice>> = http.callApi { get("api/v1/invoices/attention") }
    suspend fun invoice(obligationId: String): ApiResult<Invoice> = http.callApi { get("api/v1/obligations/$obligationId/invoice") }
    suspend fun invoicePdf(obligationId: String): ApiResult<ByteArray> = pdf("api/v1/obligations/$obligationId/invoice.pdf")
    suspend fun creditNotePdf(obligationId: String): ApiResult<ByteArray> = pdf("api/v1/obligations/$obligationId/credit-note.pdf")
    suspend fun retryCreditNote(obligationId: String): ApiResult<Unit> = http.callApi { post("api/v1/obligations/$obligationId/invoice/credit-note/retry") }
    private suspend fun pdf(path: String): ApiResult<ByteArray> = http.callApi { get(path) { timeout { requestTimeoutMillis = 40_000; socketTimeoutMillis = 40_000 } } }
    suspend fun setBuyer(obligationId: String, body: Buyer): ApiResult<Unit> = http.callApi { put("api/v1/obligations/$obligationId/buyer") { contentType(ContentType.Application.Json); setBody(body) } }
    suspend fun recordCreditNote(obligationId: String, number: String): ApiResult<Unit> = http.callApi { post("api/v1/obligations/$obligationId/invoice/credit-note") { contentType(ContentType.Application.Json); setBody(CreditNote(number)) } }

    /** Sin responder, primero el que vence antes; o respondidos, primero el más reciente. */
    suspend fun claims(answered: Boolean, limit: Int): ApiResult<List<Claim>> = http.callApi { get("api/v1/claims") { parameter("answered", answered); parameter("limit", limit) } }
    suspend fun claimSummary(): ApiResult<ClaimSummary> = http.callApi { get("api/v1/claims/summary") }
    suspend fun claimsOf(obligationId: String): ApiResult<List<Claim>> = http.callApi { get("api/v1/obligations/$obligationId/claims") }
    suspend fun registerClaim(obligationId: String, body: NewClaim): ApiResult<Claim> = http.callApi { post("api/v1/obligations/$obligationId/claims") { contentType(ContentType.Application.Json); setBody(body) } }
    /** Espera más que el envío del correo. */
    suspend fun answerClaim(id: String, text: String): ApiResult<Claim> = http.callApi { post("api/v1/claims/$id/answer") { timeout { requestTimeoutMillis = 40_000; socketTimeoutMillis = 40_000 }; contentType(ContentType.Application.Json); setBody(ClaimAnswer(text)) } }
    suspend fun claimSettings(): ApiResult<ClaimSettings> = http.callApi { get("api/v1/claim-settings") }
    suspend fun saveClaimSettings(days: Int): ApiResult<ClaimSettings> = http.callApi { put("api/v1/claim-settings") { contentType(ContentType.Application.Json); setBody(ClaimSettings(days)) } }

    /** Primero las que están por revisar. */
    suspend fun alerts(): ApiResult<List<ActivityAlert>> = http.callApi { get("api/v1/alerts") }
    suspend fun reviewAlert(id: String, note: String): ApiResult<Unit> = http.callApi { post("api/v1/alerts/$id/review") { contentType(ContentType.Application.Json); setBody(AlertReview(note)) } }
    suspend fun alertSettings(): ApiResult<AlertSettings> = http.callApi { get("api/v1/alert-settings") }
    suspend fun saveAlertEmail(email: String): ApiResult<AlertSettings> = http.callApi { put("api/v1/alert-settings") { contentType(ContentType.Application.Json); setBody(AlertEmail(email)) } }
    suspend fun availability(): ApiResult<List<MonthlyAvailability>> = http.callApi { get("api/v1/availability") }

    suspend fun failedReceipts(): ApiResult<List<FailedReceipt>> = http.callApi { get("api/v1/receipts/failed") }
    suspend fun retryReceipt(id: String): ApiResult<Unit> = http.callApi { post("api/v1/receipts/$id/retry") }
    suspend fun privacyNotice(): ApiResult<PrivacyNotice> = http.callApi { get("api/v1/privacy-notice") }
    suspend fun savePrivacyNotice(url: String): ApiResult<PrivacyNotice> = http.callApi { put("api/v1/privacy-notice") { contentType(ContentType.Application.Json); setBody(PrivacyNotice(url)) } }

    /** Lo que se eliminaría, sin hacerlo. [identifier]: correo o número de identificación. */
    suspend fun previewErasure(identifier: String): ApiResult<ErasureSummary> = http.callApi { post("api/v1/personal-data/preview") { contentType(ContentType.Application.Json); setBody(ErasureRequest(identifier)) } }
    suspend fun eraseData(identifier: String): ApiResult<ErasureSummary> = http.callApi { post("api/v1/personal-data/erasures") { contentType(ContentType.Application.Json); setBody(ErasureRequest(identifier)) } }

    suspend fun webhook(): ApiResult<Webhook> = http.callApi { get("api/v1/webhook") }
    suspend fun saveWebhook(url: String): ApiResult<Webhook> = http.callApi { put("api/v1/webhook") { contentType(ContentType.Application.Json); setBody(WebhookRequest(url)) } }
    suspend fun removeWebhook(): ApiResult<Unit> = http.callApi { delete("api/v1/webhook") }
    suspend fun testWebhook(): ApiResult<Unit> = http.callApi { post("api/v1/webhook/test") }
    suspend fun webhookDeliveries(): ApiResult<List<WebhookDelivery>> = http.callApi { get("api/v1/webhook/deliveries") { parameter("limit", 20) } }
    suspend fun retryDelivery(id: String): ApiResult<Unit> = http.callApi { post("api/v1/webhook/deliveries/$id/retry") }

    suspend fun integrations(): ApiResult<List<Integration>> = http.callApi { get("api/v1/integrations") }
    suspend fun saveIntegration(provider: String, body: IntegrationRequest): ApiResult<Integration> = http.callApi { put("api/v1/integrations/$provider") { contentType(ContentType.Application.Json); setBody(body) } }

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
    /** Organización de la cuenta, para el selector de equipos. */
    suspend fun team(): ApiResult<Team> = http.callApi { get("$managementUrl/api/v1/tenant/me") }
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

@kotlinx.serialization.Serializable class Team(val organizationName: String? = null)
