package org.stuvvion.stuvpayments.app.features.payments

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.assistant.AiTextDialog
import org.stuvvion.stuvpayments.app.platform.rememberFilePicker
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.StatusChip
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.ui.statusLabel

@Composable
fun SettlementScreen(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<SettlementReport?>(null) }
    val pick = rememberFilePicker(listOf("csv")) { file ->
        busy = true; error = null; report = null
        scope.launch {
            when (val r = api.importSettlement(file.bytes)) {
                is ApiResult.Success -> report = r.value
                is ApiResult.Failure -> error = r.error.userMessage()
            }
            busy = false
        }
    }
    Screen("Conciliación", "Compara lo que la pasarela abonó en tu banco con los pagos aprobados") {
        Text("El archivo es un CSV con las columnas: transaccion, bruto, neto, fecha (AAAA-MM-DD).", style = MaterialTheme.typography.bodyMedium)
        Button(enabled = !busy, onClick = pick) { Text(if (busy) "Importando…" else "Elegir archivo") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        report?.let { r ->
            SectionTitle("Resultado")
            GlassCard(Modifier.fillMaxWidth()) { r.totals.forEach { (k, n) -> GlassRow(statusLabel(k), trailing = { Text(n.toString()) }) } }
            if (r.differences.isEmpty()) Text("Todas las líneas cuadran.") else {
                SectionTitle("Líneas que no cuadran")
                GlassCard(Modifier.fillMaxWidth()) {
                    r.differences.forEach { d -> GlassRow("Línea ${d.line} · ${d.transaction}", "Bruto ${formatCents(d.grossCents)} · Neto ${formatCents(d.netCents)} · ${d.paidOn}", trailing = { StatusChip(d.result) }) }
                }
            }
        }
    }
}

@Composable
fun IncidentsScreen(api: PaymentsApi, isOwner: Boolean, canWrite: Boolean, onOpen: (String) -> Unit) {
    val list = rememberLoader(Unit) { api.incidents() }
    var explaining by remember { mutableStateOf<Incident?>(null) }
    var resolving by remember { mutableStateOf<Incident?>(null) }
    Screen("Diferencias", "Lo que necesita que alguien lo revise") {
        StateBox(list.loading, list.error, list.data?.isEmpty() == true, "Todo cuadra", onRetry = { list.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                list.data.orEmpty().forEach { i ->
                    GlassRow(statusLabel(i.kind), "${explain(i.kind)} · ${i.providerTransaction} · ${dateTime(i.createdAt)}",
                        trailing = { Row { if (canWrite) TextButton(onClick = { explaining = i }) { Text("Explicar con IA") }; if (isOwner) TextButton(onClick = { resolving = i }) { Text("Resolver") } } }, onClick = i.obligationId?.let { id -> { onOpen(id) } })
                }
            }
        }
        FailedReceipts(api, canWrite, onOpen)
    }
    explaining?.let { i -> AiTextDialog("Qué pasó y qué hacer", "Es una sugerencia de la IA: compruébala antes de actuar.", { explaining = null }) { api.explainIncident(i.id) } }
    resolving?.let { i ->
        var text by remember(i.id) { mutableStateOf("") }
        FormDialog("Resolver diferencia", "Marcar como resuelta", text.trim().length >= 5, { resolving = null; list.reload() }, submit = { api.resolve(i.id, text).errorOrNull() }) {
            Text(explain(i.kind)); Field("Qué se hizo", text, { text = it }, hint = "Queda guardado con tu usuario")
        }
    }
}

/** Correos de confirmación que no llegaron a salir. No ocupa sitio si no hay ninguno. */
@Composable
private fun FailedReceipts(api: PaymentsApi, canWrite: Boolean, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLoader(Unit) { api.failedReceipts() }
    var message by remember { mutableStateOf<String?>(null) }
    if (list.error == null && list.data.isNullOrEmpty() && message == null) return
    SectionTitle("Confirmaciones de pago sin enviar")
    message?.let { Text(it) }
    StateBox(list.loading, list.error, list.data?.isEmpty() == true, "No queda ninguna", onRetry = { list.reload() }) {
        Text("El correo no salió después de varios intentos. Revisa la dirección con la persona o entrégale el comprobante impreso.", style = MaterialTheme.typography.bodySmall)
        GlassCard(Modifier.fillMaxWidth()) {
            list.data.orEmpty().forEach { r ->
                GlassRow("${r.payerName} · ${formatCents(r.amountCents)}", "${if (r.refund) "Devolución" else "Pago"} del ${dateTime(r.at)} · ${r.reference} · ${r.payerEmail}",
                    trailing = { if (canWrite) TextButton(onClick = { scope.launch { message = api.retryReceipt(r.id).errorOrNull() ?: "En camino a ${r.payerEmail}"; list.reload() } }) { Text("Reenviar") } }, onClick = { onOpen(r.obligationId) })
            }
        }
    }
}

private fun explain(kind: String) = when (kind) {
    "AMOUNT_MISMATCH" -> "La pasarela aprobó un importe distinto; el cobro sigue pendiente"
    "EXCESS_PAYMENT" -> "Se pagó un cobro que ya no estaba pendiente; ábrelo y pulsa Devolver"
    "PARTIAL_REFUND" -> "Se devolvió una parte desde la pasarela"
    "DISPUTE" -> "El titular de la tarjeta desconoce el cobro; responde en la pasarela"
    "SETTLEMENT_MISMATCH" -> "El archivo de liquidación trae otro importe"
    "SETTLEMENT_OF_REVERSED" -> "Se abonó un pago que ya se había devuelto"
    else -> kind
}
