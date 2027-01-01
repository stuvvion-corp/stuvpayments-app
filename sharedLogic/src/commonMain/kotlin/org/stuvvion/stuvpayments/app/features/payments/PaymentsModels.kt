package org.stuvvion.stuvpayments.app.features.payments

import kotlinx.serialization.Serializable

/** QR fijo de un local o caja. [url] es lo que va dentro del QR. [amountCents] null: quien paga escribe el valor. */
@Serializable data class CollectionPoint(
    val id: String, val code: String, val name: String, val branch: String, val register: String, val concept: String, val amountCents: Long? = null, val vatPercent: Double,
    val active: Boolean, val url: String,
)
/** [code] solo cuenta al crear. */
@Serializable data class PointRequest(
    val code: String, val name: String, val branch: String, val register: String, val concept: String, val amountCents: Long?, val vatPercent: Double, val active: Boolean,
)
@Serializable class PayerCorrection(val payerName: String, val payerEmail: String)

@Serializable class RemittanceStatus(val enabled: Boolean, val provider: String? = null, val simulated: Boolean = false)
/** [method]: CASH_PICKUP o BANK_ACCOUNT. [document] y [account] llegan ocultos. */
@Serializable data class Beneficiary(val id: String, val name: String, val country: String, val method: String, val document: String, val account: String? = null)
@Serializable class BeneficiaryRequest(val name: String, val country: String, val method: String, val document: String, val account: String?)
/** [direction]: SEND o RECEIVE. */
@Serializable class QuoteRequest(val beneficiaryId: String, val direction: String, val amountCents: Long, val currency: String)
@Serializable class RemittanceQuote(val id: String, val direction: String, val amountCents: Long, val feeCents: Long, val currency: String, val rate: Double, val receiveAmount: Double, val expiresAt: String)
@Serializable class SendRemittance(val quoteId: String)
@Serializable class TransferEvent(val status: String, val at: String)
@Serializable class Transfer(val id: String, val status: String, val beneficiary: Beneficiary, val quote: RemittanceQuote, val createdAt: String, val events: List<TransferEvent>)

@Serializable class Summary(
    val pendingCount: Long, val pendingCents: Long, val overdueCount: Long, val overdueCents: Long, val unsettledCount: Long, val unsettledCents: Long, val openIncidents: Long,
)

@Serializable data class Obligation(
    val id: String, val reference: String, val payerName: String, val payerEmail: String, val concept: String, val amountCents: Long, val vatPercent: Double,
    val dueDate: String? = null, val status: String, val paymentUrl: String, val createdAt: String,
    /** A nombre de quién va la factura. null: consumidor final. */
    val buyer: Buyer? = null,
)

/** [idType]: RUC, CEDULA, PASSPORT o FOREIGN. */
@Serializable data class Buyer(val idType: String, val idNumber: String, val name: String, val address: String? = null)

@Serializable class Payment(
    val id: String, val obligationId: String, val providerTransaction: String, val authorizationCode: String? = null, val amountCents: Long, val excess: Boolean, val status: String,
    val approvedAt: String, val settledAt: String? = null, val netCents: Long? = null,
    /** CARD pasa por la pasarela de pago; CASH, TRANSFER y OTHER los registra una persona o un sistema. */
    val channel: String = "CARD", val refundRequestedAt: String? = null,
)
@Serializable class DirectPayment(val channel: String, val amountCents: Long, val receipt: String?)

@Serializable class ObligationDetail(val obligation: Obligation, val payments: List<Payment>)

@Serializable class NewObligation(
    val reference: String, val payerName: String, val payerEmail: String, val concept: String, val amountCents: Long, val vatPercent: Double, val dueDate: String? = null, val buyer: Buyer? = null,
)

/** [hidden]: se escribe oculto y el servidor no lo devuelve; vacío al guardar conserva el guardado. */
@Serializable class IntegrationField(val name: String, val label: String, val hidden: Boolean, val hint: String = "", val value: String = "")
@Serializable class Integration(
    val provider: String, val name: String, val description: String, val configured: Boolean, val enabled: Boolean, val displayName: String,
    val environment: String, val callbackUrl: String, val fields: List<IntegrationField>,
)
@Serializable class IntegrationRequest(val displayName: String, val environment: String, val values: Map<String, String>, val enabled: Boolean)

@Serializable class Incident(val id: String, val kind: String, val providerTransaction: String, val obligationId: String? = null, val detail: String, val createdAt: String)
@Serializable class Resolution(val resolution: String)

@Serializable class SettlementRow(val line: Int, val transaction: String, val grossCents: Long, val netCents: Long, val paidOn: String, val result: String)
@Serializable class SettlementReport(val id: String, val totals: Map<String, Int>, val differences: List<SettlementRow>)

/** [day]: 1 lunes a 7 domingo. Horas "HH:mm". */
@Serializable data class AccessWindow(val day: Int, val from: String, val to: String)
/** [userId] null: regla general. */
@Serializable class AccessSchedule(val userId: String? = null, val timeZone: String, val windows: List<AccessWindow>)
@Serializable class MyAccess(val allowedNow: Boolean, val schedule: AccessSchedule? = null, val readOnly: Boolean = false, val canRecordPayments: Boolean = false)
@Serializable class ReadOnlyFlag(val readOnly: Boolean)
@Serializable class CashierFlag(val allowed: Boolean)
/** [cutoff] "HH:mm" o null: medianoche. */
@Serializable data class CollectionCalendar(val cutoff: String? = null, val skipWeekends: Boolean, val holidays: List<String>)
@Serializable class DailyClose(
    val day: String, val channel: String, val count: Long, val grossCents: Long, val refundCount: Long, val refundCents: Long, val settledCount: Long, val netCents: Long,
)
@Serializable class AuditEvent(val id: Long, val at: String, val actor: String, val email: String? = null, val ip: String, val action: String, val target: String, val status: Int)
@Serializable class ApiKeyRequest(val name: String, val canRecordPayments: Boolean)
/** [secret] solo llega al crearla. */
@Serializable class ApiKey(val id: String, val name: String, val prefix: String, val createdAt: String, val revokedAt: String? = null, val canRecordPayments: Boolean = false, val secret: String? = null)
@Serializable class Member(val id: String, val email: String, val displayName: String, val role: String, val enabled: Boolean)

@Serializable class Statement(val statement: String)
/** [image]: PNG en base64. */
@Serializable class SignatureRequest(val signerName: String, val signerDocument: String, val statement: String, val image: String)
@Serializable class Signature(val id: String, val signerName: String, val signerDocument: String, val statement: String, val image: String, val evidenceHash: String, val capturedAt: String)

/** [limit] 0: el plan no incluye IA. [renewsOn]: cuándo vuelve a contar desde cero. */
@Serializable class TokenStatus(val limit: Long, val used: Long, val available: Long, val renewsOn: String)
@Serializable class ReminderRequest(val tone: String)
@Serializable class Question(val question: String)
@Serializable class AiText(val text: String)
@Serializable class FoundCharge(val id: String, val reference: String, val payerName: String, val concept: String, val amountCents: Long, val dueDate: String? = null, val status: String)
/** Cómo entendió la IA la pregunta. */
@Serializable data class ChargeFilter(
    val status: String? = null, val minDaysOverdue: Int? = null, val dueFrom: String? = null, val dueTo: String? = null, val createdFrom: String? = null, val createdTo: String? = null,
    val paidFrom: String? = null, val paidTo: String? = null, val payer: String? = null, val minCents: Long? = null, val maxCents: Long? = null,
)
/** [count] y [totalCents] son de todos los cobros que cumplen, aunque [items] traiga solo los primeros. */
@Serializable class Answer(val understood: Boolean, val filter: ChargeFilter? = null, val count: Long, val totalCents: Long, val items: List<FoundCharge>)

/** [days] respecto al vencimiento: -3 es tres días antes. [available] false: el servidor no tiene correo configurado. */
@Serializable class ReminderRule(val enabled: Boolean, val days: List<Int>, val replyTo: String, val subject: String, val body: String, val available: Boolean = true)
@Serializable class Reminder(val id: String, val automatic: Boolean, val recipient: String, val status: String, val createdAt: String)
@Serializable class ReminderText(val text: String)

@Serializable class InvoicingSettings(val available: Boolean, val enabled: Boolean, val emissionPointId: String? = null, val emissionPoint: String? = null)
@Serializable class InvoicingSettingsRequest(val enabled: Boolean, val emissionPointId: String)
/** [environment]: 1 pruebas, 2 producción. */
@Serializable data class EmissionPoint(val id: String, val label: String, val environment: Int, val hasCertificate: Boolean)
@Serializable class Invoice(
    val obligationId: String, val reference: String, val payerName: String, val amountCents: Long, val status: String, val totalCents: Long? = null, val authorizationNumber: String? = null,
    val lastError: String? = null, val hasPdf: Boolean = false, val refunded: Boolean = false, val needsCreditNote: Boolean = false, val creditNote: String? = null,
    /** PENDING, SENT, AUTHORIZED, REJECTED o NOT_ALLOWED. */
    val creditNoteStatus: String? = null, val creditNoteError: String? = null, val hasCreditNotePdf: Boolean = false,
)
@Serializable class CreditNote(val number: String)

/** [fromPayer]: lo presentó la persona desde la página de pago. [emailed]: solo al responder. */
@Serializable class Claim(
    val id: String, val number: String, val obligationId: String, val kind: String, val claimant: String, val contact: String, val description: String, val happenedOn: String, val request: String,
    val fromPayer: Boolean, val createdAt: String, val dueOn: String, val overdue: Boolean, val answer: String? = null, val answeredAt: String? = null, val emailed: Boolean? = null,
)
@Serializable class NewClaim(val kind: String, val claimant: String, val contact: String, val description: String, val happenedOn: String, val request: String)
/** [received], [answered], [onTimePercent] y [averageHours] son de los últimos 30 días. */
@Serializable class ClaimSummary(val open: Long, val overdue: Long, val received: Long, val answered: Long, val onTimePercent: Int? = null, val averageHours: Double? = null)
@Serializable class ClaimSettings(val responseDays: Int)
@Serializable class ClaimAnswer(val text: String)

@Serializable class ActivityAlert(val id: String, val kind: String, val who: String, val day: String, val count: Long, val createdAt: String, val reviewedAt: String? = null, val note: String? = null)
@Serializable class AlertReview(val note: String)
@Serializable class AlertEmail(val email: String)
/** [available] false: el servidor no tiene correo configurado. */
@Serializable class AlertSettings(val email: String, val available: Boolean)

@Serializable class Outage(val from: String, val to: String)
/** [outages]: primero la más reciente. */
@Serializable class MonthlyAvailability(val month: String, val percent: Double, val downSeconds: Long, val outages: List<Outage>)

/** [requireBuyer]: cada cobro nuevo debe identificar al cliente. */
@Serializable class ChargeSettings(val requireBuyer: Boolean)

/** Correo de confirmación que no salió. [refund]: confirma una devolución. */
@Serializable class FailedReceipt(val id: String, val obligationId: String, val refund: Boolean, val reference: String, val payerName: String, val payerEmail: String, val amountCents: Long, val at: String)
/** [url] vacía: sin aviso. */
@Serializable class PrivacyNotice(val url: String)

@Serializable class ErasureRequest(val identifier: String)
/** [retained] se conservan hasta [retainedUntil] como máximo, sin el correo. [pending] no se tocan. */
@Serializable class ErasureSummary(val erased: Int, val retained: Int, val pending: Int, val retainedUntil: String? = null, val otherErased: Int = 0, val otherRetained: Int = 0)

@Serializable class ImportFailure(val line: Int, val reason: String)
@Serializable class ImportResult(val accepted: Int, val failed: List<ImportFailure>)

/** [status]: DRAFT, APPROVED, PAID o CANCELLED. */
@Serializable data class Batch(val id: String, val name: String, val status: String, val count: Int, val totalCents: Long, val createdAt: String, val exportedAt: String? = null)
@Serializable class DisbursementSettings(val selfApproval: Boolean)
/** [status]: PENDING, PAID o REJECTED. [document] y [account] llegan ocultos. */
@Serializable class PayoutItem(val line: Int, val name: String, val document: String, val bank: String, val accountType: String, val account: String, val amountCents: Long, val concept: String, val status: String, val detail: String? = null)
@Serializable class BatchDetail(val batch: Batch, val items: List<PayoutItem>)
@Serializable class PaidRequest(val reference: String)
@Serializable class RejectRequest(val reason: String)

@Serializable class PartnerBrand(val name: String, val color: String, val support: String, val hasLogo: Boolean = false)
@Serializable class PartnerStatus(val isPartner: Boolean, val brand: PartnerBrand? = null, val partnerName: String? = null, val linkedAt: String? = null, val partnerColor: String? = null, val partnerLogo: String? = null, val commissionBps: Int? = null)
@Serializable class CommissionRequest(val bps: Int)
@Serializable class BrandRequest(val name: String, val color: String, val support: String)
@Serializable class InviteRequest(val label: String)
@Serializable class Invite(val code: String, val expiresAt: String)
@Serializable class JoinRequest(val code: String)
@Serializable class Merchant(val id: String, val label: String, val name: String, val paidCount: Long, val paidCents: Long, val pendingCount: Long, val pendingCents: Long, val commissionBps: Int = 0, val commissionCents: Long = 0)

@Serializable class WebhookRequest(val url: String)
/** [secret] solo llega al crearlo. */
@Serializable class Webhook(val url: String? = null, val secret: String? = null)
/** [lastStatus] 0: no hubo respuesta. */
@Serializable class WebhookDelivery(val id: String, val type: String, val createdAt: String, val attempts: Int, val lastStatus: Int? = null, val deliveredAt: String? = null, val pending: Boolean)
