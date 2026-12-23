package org.stuvvion.stuvpayments.app.features.claims

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.features.control.Period
import org.stuvvion.stuvpayments.app.features.payments.Claim
import org.stuvvion.stuvpayments.app.features.payments.NewClaim
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.InfoRow
import org.stuvvion.stuvpayments.app.ui.Picker
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.ui.today

private const val LIMIT = 200
private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val KINDS = listOf("NOT_RECOGNIZED", "DUPLICATE", "WRONG_AMOUNT", "NOT_REFLECTED", "REFUND", "OTHER")

private fun kindLabel(kind: String) = when (kind) {
    "NOT_RECOGNIZED" -> "No reconoce el cobro"
    "DUPLICATE" -> "Le cobraron dos veces"
    "WRONG_AMOUNT" -> "El valor no es correcto"
    "NOT_REFLECTED" -> "Pagó y sigue pendiente"
    "REFUND" -> "Pide una devolución"
    "OTHER" -> "Otro motivo"
    else -> kind
}

@Composable
fun ClaimsScreen(api: PaymentsApi, isOwner: Boolean, canWrite: Boolean, onOpen: (String) -> Unit) {
    var answered by remember { mutableStateOf(false) }
    val claims = rememberLoader(answered) { api.claims(answered, LIMIT) }
    val summary = rememberLoader(Unit) { api.claimSummary() }
    var selected by remember { mutableStateOf<Claim?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val reload = { claims.reload(); summary.reload() }
    Screen("Reclamos", "Quien paga los presenta desde su enlace de pago. Los que lleguen por otra vía se registran dentro del cobro") {
        summary.data?.let { s ->
            Text("${s.open} por responder" + if (s.overdue > 0) ", ${s.overdue} fuera de plazo" else "", style = MaterialTheme.typography.titleMedium, color = if (s.overdue > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            if (s.answered > 0) Text("Últimos 30 días: ${s.received} recibidos, ${s.answered} respondidos, ${s.onTimePercent} % a tiempo, ${duration(s.averageHours ?: 0.0)} en promedio", style = MaterialTheme.typography.bodySmall)
        }
        Row2 {
            FilterChip(!answered, { answered = false }, { Text("Por responder") })
            FilterChip(answered, { answered = true }, { Text("Respondidos") })
        }
        notice?.let { Text(it) }
        StateBox(claims.loading, claims.error, claims.data?.isEmpty() == true, if (answered) "Aún no hay respuestas" else "No hay reclamos por responder", onRetry = { reload() }) {
            GlassCard(Modifier.fillMaxWidth()) { claims.data.orEmpty().forEach { ClaimRow(it) { selected = it } } }
            if (claims.data.orEmpty().size == LIMIT) Text("Se muestran los primeros $LIMIT. El archivo trae todos.", style = MaterialTheme.typography.bodySmall)
        }
        SectionTitle("Descargar")
        Period(api, listOf("claims.csv" to "Reclamos")) { _, _ -> }
        if (isOwner) ResponseDays(api)
    }
    selected?.let { c -> ClaimDialog(api, c, canWrite, onOpen = { onOpen(c.obligationId) }, onAnswered = { notice = it; reload() }) { selected = null } }
}

/** Horas con hasta dos días; después, días. */
internal fun duration(hours: Double): String = if (hours < 48) "${hours.toInt()} h" else "${(hours / 24).toInt()} días"

@Composable
private fun ClaimRow(c: Claim, onClick: () -> Unit) = GlassRow(
    "${c.number} · ${kindLabel(c.kind)}", "${c.claimant} · Recibido ${dateTime(c.createdAt)}",
    trailing = {
        val answeredAt = c.answeredAt
        if (answeredAt != null) Text("Respondido ${dateTime(answeredAt).take(10)}")
        else Text(if (c.overdue) "Venció ${c.dueOn}" else "Hasta ${c.dueOn}", color = if (c.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }, onClick = onClick,
)

@Composable
private fun ClaimDialog(api: PaymentsApi, c: Claim, canWrite: Boolean, onOpen: (() -> Unit)?, onAnswered: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(c.id) { mutableStateOf("") }
    val open = c.answeredAt == null
    val writing = open && canWrite
    FormDialog("Reclamo ${c.number}", if (writing) "Responder" else "Cerrar", !writing || text.trim().length in 10..2000, onDismiss, submit = {
        if (!writing) null
        else when (val r = api.answerClaim(c.id, text)) {
            is ApiResult.Success -> { onAnswered(if (r.value.emailed == true) "Respuesta enviada por correo y publicada en la página del cobro." else "La respuesta está en la página del cobro. No salió por correo: avisa a la persona (${c.contact.ifEmpty { "sin contacto" }})."); null }
            is ApiResult.Failure -> r.errorOrNull()
        }
    }) {
        InfoRow("Motivo", kindLabel(c.kind)); InfoRow("Persona", c.claimant); InfoRow("Contacto", c.contact.ifEmpty { "Eliminado" })
        InfoRow("Recibido", "${dateTime(c.createdAt)}, ${if (c.fromPayer) "página de pago" else "registrado aquí"}"); InfoRow("Fecha del problema", c.happenedOn); InfoRow("Responder hasta", c.dueOn)
        Text("Qué pasó", style = MaterialTheme.typography.labelLarge); Text(c.description.ifEmpty { "Eliminado" })
        Text("Qué pide", style = MaterialTheme.typography.labelLarge); Text(c.request.ifEmpty { "Eliminado" })
        if (!open) { Text("Respuesta del ${dateTime(c.answeredAt)}", style = MaterialTheme.typography.labelLarge); Text(c.answer.orEmpty().ifEmpty { "Eliminada" }) }
        if (writing) LongField("Respuesta", text, "Quien tenga el enlace del cobro podrá leerla. No se puede cambiar después") { text = it }
        if (onOpen != null) TextButton(onClick = onOpen) { Text("Abrir el cobro") }
    }
}

@Composable
private fun LongField(label: String, value: String, hint: String? = null, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, minLines = 3, maxLines = 8, supportingText = hint?.let { { Text(it) } })

/** Reclamos de un cobro, con el registro de los que llegan en persona, por teléfono o por mensaje. */
@Composable
fun ClaimSection(api: PaymentsApi, obligationId: String, payerName: String, payerEmail: String, canWrite: Boolean) {
    val claims = rememberLoader(obligationId) { api.claimsOf(obligationId) }
    var selected by remember { mutableStateOf<Claim?>(null) }
    var registering by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    SectionTitle("Reclamos")
    if (canWrite) OutlinedButton(onClick = { registering = true }) { Text("Registrar reclamo") }
    notice?.let { Text(it) }
    StateBox(claims.loading, claims.error, claims.data?.isEmpty() == true, "Sin reclamos", onRetry = { claims.reload() }) {
        GlassCard(Modifier.fillMaxWidth()) { claims.data.orEmpty().forEach { ClaimRow(it) { selected = it } } }
    }
    selected?.let { c -> ClaimDialog(api, c, canWrite, onOpen = null, onAnswered = { notice = it; claims.reload() }) { selected = null } }
    if (registering) NewClaimDialog(api, obligationId, payerName, payerEmail, onSaved = { notice = "Reclamo ${it.number} registrado. Responde hasta el ${it.dueOn}."; claims.reload() }) { registering = false }
}

@Composable
private fun NewClaimDialog(api: PaymentsApi, obligationId: String, payerName: String, payerEmail: String, onSaved: (Claim) -> Unit, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf<String?>(null) }
    var claimant by remember { mutableStateOf(payerName) }
    var contact by remember { mutableStateOf(payerEmail) }
    var happenedOn by remember { mutableStateOf(today()) }
    var description by remember { mutableStateOf("") }
    var request by remember { mutableStateOf("") }
    val dateOk = DATE.matches(happenedOn) && happenedOn <= today()
    val ok = kind != null && claimant.trim().length >= 3 && contact.trim().length >= 7 && dateOk && description.trim().length >= 10 && request.trim().length >= 3
    FormDialog("Registrar reclamo", "Registrar", ok, onDismiss, submit = {
        when (val r = api.registerClaim(obligationId, NewClaim(kind!!, claimant, contact, description, happenedOn, request))) {
            is ApiResult.Success -> { onSaved(r.value); null }
            is ApiResult.Failure -> r.errorOrNull()
        }
    }) {
        Picker("Motivo", KINDS, kind, ::kindLabel, { kind = it })
        Field("Fecha del problema", happenedOn, { happenedOn = it.trim() }, error = if (dateOk) null else "AAAA-MM-DD, no futura")
        LongField("Qué pasó", description) { description = it }
        LongField("Qué pide", request) { request = it }
        Field("Persona que reclama", claimant, { claimant = it })
        Field("Correo o teléfono", contact, { contact = it }, hint = "Con un correo, la respuesta le llega sola")
    }
}

@Composable
private fun ResponseDays(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val settings = rememberLoader(Unit) { api.claimSettings() }
    var days by remember(settings.data) { mutableStateOf(settings.data?.responseDays?.toString().orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    val value = days.toIntOrNull()?.takeIf { it in 1..30 }
    SectionTitle("Plazo de respuesta")
    StateBox(settings.loading, settings.error, onRetry = { settings.reload() }) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Días calendario para responder", days, { days = it.trim() }, error = if (value == null) "De 1 a 30" else null, hint = "Vale para los reclamos nuevos. Confirma con tu abogado el plazo que te exige la ley o el contrato")
            message?.let { Text(it) }
            Button(enabled = value != null, onClick = { scope.launch { message = api.saveClaimSettings(value!!).errorOrNull() ?: "Guardado" } }) { Text("Guardar plazo") }
        }
    }
}
