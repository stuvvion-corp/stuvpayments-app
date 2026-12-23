package org.stuvvion.stuvpayments.app.features.payments

import kotlinx.serialization.Serializable

@Serializable class Summary(
    val pendingCount: Long, val pendingCents: Long, val overdueCount: Long, val overdueCents: Long, val unsettledCount: Long, val unsettledCents: Long, val openIncidents: Long,
)

@Serializable data class Obligation(
    val id: String, val reference: String, val payerName: String, val payerEmail: String, val concept: String, val amountCents: Long, val vatPercent: Double,
    val dueDate: String? = null, val status: String, val paymentUrl: String, val createdAt: String,
)

@Serializable class Payment(
    val id: String, val obligationId: String, val providerTransaction: String, val authorizationCode: String? = null, val amountCents: Long, val excess: Boolean, val status: String,
    val approvedAt: String, val settledAt: String? = null, val netCents: Long? = null,
)

@Serializable class ObligationDetail(val obligation: Obligation, val payments: List<Payment>)

@Serializable class NewObligation(
    val reference: String, val payerName: String, val payerEmail: String, val concept: String, val amountCents: Long, val vatPercent: Double, val dueDate: String? = null,
)

@Serializable class NuveiAccount(val displayName: String, val environment: String, val appCode: String, val enabled: Boolean, val callbackUrl: String)
@Serializable class NuveiAccountRequest(val displayName: String, val environment: String, val appCode: String, val appKey: String?, val enabled: Boolean)

@Serializable class Incident(val id: String, val kind: String, val providerTransaction: String, val obligationId: String? = null, val detail: String, val createdAt: String)
@Serializable class Resolution(val resolution: String)

@Serializable class SettlementRow(val line: Int, val transaction: String, val grossCents: Long, val netCents: Long, val paidOn: String, val result: String)
@Serializable class SettlementReport(val id: String, val totals: Map<String, Int>, val differences: List<SettlementRow>)

/** [day]: 1 lunes a 7 domingo. Horas "HH:mm". */
@Serializable data class AccessWindow(val day: Int, val from: String, val to: String)
/** [userId] null: regla general. */
@Serializable class AccessSchedule(val userId: String? = null, val timeZone: String, val windows: List<AccessWindow>)
@Serializable class MyAccess(val allowedNow: Boolean, val schedule: AccessSchedule? = null)
@Serializable class Member(val id: String, val email: String, val displayName: String, val role: String, val enabled: Boolean)

@Serializable class Statement(val statement: String)
/** [image]: PNG en base64. */
@Serializable class SignatureRequest(val signerName: String, val signerDocument: String, val statement: String, val image: String)
@Serializable class Signature(val id: String, val signerName: String, val signerDocument: String, val statement: String, val image: String, val evidenceHash: String, val capturedAt: String)
