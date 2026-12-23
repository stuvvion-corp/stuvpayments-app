@file:Suppress("DEPRECATION") // LocalClipboard aún no tiene API común para texto

package org.stuvvion.stuvpayments.app.features.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.AiText
import org.stuvvion.stuvpayments.app.features.payments.Answer
import org.stuvvion.stuvpayments.app.features.payments.ChargeFilter
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.TokenStatus
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.StatusChip
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.ui.statusLabel

private val EXAMPLES = listOf("¿Quién me debe más de 30 días?", "¿Qué vence esta semana?", "¿Cuánto cobré este mes?", "Los pendientes de más de 100 dólares")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(api: PaymentsApi, isOwner: Boolean, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val tokens = rememberLoader(Unit) { api.tokens() }
    var question by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf<Answer?>(null) }
    fun ask() {
        if (busy || question.trim().length < 5) return
        busy = true; error = null; answer = null
        scope.launch {
            when (val r = api.ask(question.trim())) { is ApiResult.Success -> answer = r.value; is ApiResult.Failure -> error = r.error.userMessage() }
            busy = false
            tokens.reload()
        }
    }

    Screen("Asistente", "Pregunta por tus cobros. Las sumas las hace el sistema, no la IA") {
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(question, { question = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Tu pregunta") }, maxLines = 3)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { EXAMPLES.forEach { e -> SuggestionChip(onClick = { question = e }, label = { Text(e) }) } }
            Button(enabled = !busy && question.trim().length >= 5, onClick = ::ask) { Text(if (busy) "Pensando…" else "Preguntar") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        answer?.let { AnswerView(it, onOpen) }
        SectionTitle("Tokens de IA")
        StateBox(tokens.loading && tokens.data == null, tokens.error, onRetry = { tokens.reload() }) { tokens.data?.let { TokensView(api, it, isOwner) { tokens.reload() } } }
    }
}

@Composable
private fun AnswerView(a: Answer, onOpen: (String) -> Unit) {
    val filter = a.filter
    if (!a.understood || filter == null) return Text("Solo puedo responder preguntas sobre tus cobros. Prueba con uno de los ejemplos.")
    Text(describe(filter), style = MaterialTheme.typography.bodyMedium)
    Text("${formatCents(a.totalCents)} en ${a.count} ${if (a.count == 1L) "cobro" else "cobros"}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    if (a.items.isNotEmpty()) GlassCard(Modifier.fillMaxWidth()) {
        a.items.forEach { i ->
            GlassRow("${i.payerName} · ${formatCents(i.amountCents)}", "${i.reference} · ${i.concept}${i.dueDate?.let { " · Vence $it" }.orEmpty()}", trailing = { StatusChip(i.status) }, onClick = { onOpen(i.id) })
        }
    }
    if (a.items.size < a.count) Text("Se muestran los primeros ${a.items.size}. El total incluye todos.", style = MaterialTheme.typography.bodySmall)
}

/** Lo que se buscó de verdad: así se nota si la IA entendió otra cosa. */
internal fun describe(f: ChargeFilter): String {
    fun range(from: String?, to: String?) = when { from != null && from == to -> "el $from"; from != null && to != null -> "del $from al $to"; from != null -> "desde el $from"; else -> "hasta el $to" }
    val parts = buildList {
        f.status?.let { add("estado ${statusLabel(it).lowercase()}") }
        f.payer?.let { add("quien paga contiene «$it»") }
        f.minDaysOverdue?.let { add(when (it) { 0 -> "vencen hoy o ya vencieron"; 1 -> "vencidos"; else -> "vencidos hace $it días o más" }) }
        if (f.dueFrom != null || f.dueTo != null) add("vencen ${range(f.dueFrom, f.dueTo)}")
        if (f.createdFrom != null || f.createdTo != null) add("creados ${range(f.createdFrom, f.createdTo)}")
        if (f.paidFrom != null || f.paidTo != null) add("pagados ${range(f.paidFrom, f.paidTo)}")
        f.minCents?.let { add("desde ${formatCents(it)}") }
        f.maxCents?.let { add("hasta ${formatCents(it)}") }
    }
    return if (parts.isEmpty()) "Busqué: todos los cobros" else "Busqué: ${parts.joinToString(", ")}"
}

private fun thousands(n: Long): String = (if (n < 0) "-" else "") + (if (n < 0) -n else n).toString().reversed().chunked(3).joinToString(".").reversed()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TokensView(api: PaymentsApi, status: TokenStatus, isOwner: Boolean, onRefresh: () -> Unit) {
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // Una clave por paquete mientras la pantalla está abierta: pulsar dos veces abre el mismo pago.
    val keys = remember { mutableMapOf<Long, String>() }
    Text("${thousands(status.available)} disponibles", style = MaterialTheme.typography.titleMedium)
    Text("Cada consulta gasta tokens. Al agotarse, la IA se detiene hasta la próxima compra; el resto del sistema sigue igual.", style = MaterialTheme.typography.bodySmall)
    when {
        status.packages.isEmpty() -> Text("Los tokens todavía no están a la venta.")
        !isOwner -> Text("Los compra un administrador de tu organización.")
        else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            status.packages.forEach { p ->
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        when (val r = api.buyTokens(keys.getOrPut(p.tokens) { PaymentsApi.newKey() }, p.tokens)) {
                            is ApiResult.Success -> { browser.openUri(r.value.paymentUrl); keys.remove(p.tokens); message = "Paga en la página que se abrió. Los tokens se activan solos al confirmarse el pago." }
                            is ApiResult.Failure -> message = r.error.userMessage()
                        }
                        busy = false
                    }
                }) { Text("${thousands(p.tokens)} por ${formatCents(p.amountCents)}") }
            }
            TextButton(onClick = onRefresh) { Text("Actualizar saldo") }
        }
    }
    message?.let { Text(it) }
    if (status.entries.isNotEmpty()) GlassCard(Modifier.fillMaxWidth()) {
        status.entries.take(10).forEach { e -> GlassRow(movement(e.kind, e.operation), dateTime(e.at), trailing = { Text(thousands(e.tokens)) }) }
    }
}

private fun movement(kind: String, operation: String?) = when (kind) {
    "PURCHASE" -> "Compra"
    "REFUND" -> "Compra devuelta"
    else -> when (operation) { "ASK" -> "Pregunta"; "DRAFT_REMINDER" -> "Recordatorio"; "EXPLAIN_INCIDENT" -> "Explicación de una diferencia"; else -> "Consulta" }
}

/** Pide un texto a la IA al abrirse y permite copiarlo. */
@Composable
fun AiTextDialog(title: String, note: String, onClose: () -> Unit, load: suspend () -> ApiResult<AiText>) {
    val text = rememberLoader(Unit) { load() }
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onClose, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StateBox(text.loading, text.error, onRetry = { text.reload() }) { Text(text.data?.text.orEmpty()); Text(note, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { Button(enabled = text.data != null, onClick = { text.data?.let { clipboard.setText(AnnotatedString(it.text)) }; onClose() }) { Text("Copiar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
    )
}

/** La persona revisa y edita el texto; solo sale al pulsar Enviar. */
@Composable
fun ReminderDialog(api: PaymentsApi, obligationId: String, recipient: String, onClose: (sent: Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var firm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun draft() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            when (val r = api.draftReminder(obligationId, firm)) { is ApiResult.Success -> text = r.value.text; is ApiResult.Failure -> error = r.error.userMessage() }
            busy = false
        }
    }
    fun send() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            when (val r = api.sendReminder(obligationId, text)) { is ApiResult.Success -> onClose(true); is ApiResult.Failure -> error = r.error.userMessage() }
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = { onClose(false) }, title = { Text("Recordatorio de pago") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!firm, { firm = false }, { Text("Amable") }); FilterChip(firm, { firm = true }, { Text("Firme") })
                    TextButton(enabled = !busy, onClick = ::draft) { Text("Escribir con IA") }
                }
                if (busy) CircularProgressIndicator() else OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Mensaje") }, minLines = 5)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Se enviará a $recipient, con el enlace de pago. Revísalo antes: la IA no recibe el nombre, el correo ni el enlace de quien paga.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(enabled = !busy && text.trim().length >= 20, onClick = ::send) { Text("Enviar por correo") } },
        dismissButton = {
            Row {
                TextButton(enabled = text.isNotBlank(), onClick = { clipboard.setText(AnnotatedString(text)); onClose(false) }) { Text("Copiar") }
                TextButton(onClick = { onClose(false) }) { Text("Cerrar") }
            }
        },
    )
}
