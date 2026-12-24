package org.stuvvion.stuvpayments.app.features.disbursements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.features.payments.Batch
import org.stuvvion.stuvpayments.app.features.payments.DisbursementSettings
import org.stuvvion.stuvpayments.app.platform.rememberFilePicker
import org.stuvvion.stuvpayments.app.platform.rememberFileSaver
import org.stuvvion.stuvpayments.app.ui.dateTime

private fun batchStatus(s: String) = when (s) { "DRAFT" -> "Por aprobar"; "APPROVED" -> "Aprobada"; "PAID" -> "Pagada"; "CANCELLED" -> "Cancelada"; else -> s }
private fun itemStatus(s: String) = when (s) { "PENDING" -> "Por pagar"; "PAID" -> "Pagada"; "REJECTED" -> "Rechazada"; else -> s }

/** Órdenes de pago a terceros. La organización paga en su banco: aquí no se mueve dinero. */
@Composable
fun DisbursementsScreen(api: PaymentsApi, isOwner: Boolean) {
    var open by remember { mutableStateOf<String?>(null) }
    // Los operadores solo preparan la orden: verla y aprobarla es del propietario.
    val batches = rememberLoader(Unit) { if (isOwner) api.batches() else ApiResult.Success(emptyList()) }
    val selfApproval = rememberLoader("self-approval") { if (isOwner) api.disbursementSettings() else ApiResult.Success(DisbursementSettings(false)) }
    val id = open
    if (id != null) { BatchScreen(api, id) { open = null; batches.reload() }; return }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val pick = rememberFilePicker(listOf("csv")) { file ->
        scope.launch {
            when (val r = api.createBatch(name.trim(), file.bytes)) {
                is ApiResult.Success -> { name = ""; if (isOwner) { message = null; open = r.value.id } else message = "Orden cargada. El propietario debe aprobarla." }
                is ApiResult.Failure -> message = r.error.userMessage()
            }
        }
    }
    Screen("Órdenes de pago", "Prepara pagos a proveedores o personal y págalos en tu banco. Aquí no se mueve dinero") {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Nombre de la orden", name, { name = it })
            Button(enabled = name.isNotBlank(), onClick = pick) { Text("Cargar archivo") }
            Text("CSV con las columnas: nombre, documento, banco, tipo (AHORROS o CORRIENTE), cuenta, valor, concepto.", style = MaterialTheme.typography.bodySmall)
            message?.let { Text(it) }
            selfApproval.data?.takeIf { isOwner }?.let { current ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Switch(current.selfApproval, { allowed -> scope.launch { message = api.saveDisbursementSettings(allowed).errorOrNull(); selfApproval.reload() } })
                    Text("Puedo aprobar las órdenes que yo preparo (si no hay una segunda persona)")
                }
            }
        }
        if (!isOwner) return@Screen
        StateBox(batches.loading, batches.error, batches.data?.isEmpty() == true, "Todavía no hay órdenes", onRetry = { batches.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                batches.data.orEmpty().forEach { b ->
                    GlassRow("${b.name} · ${formatCents(b.totalCents)}", "${batchStatus(b.status)} · ${b.count} pagos · ${dateTime(b.createdAt)}", onClick = { open = b.id })
                }
            }
        }
    }
}

@Composable
private fun BatchScreen(api: PaymentsApi, id: String, onBack: () -> Unit) {
    val detail = rememberLoader(id) { api.batch(id) }
    val save = rememberFileSaver()
    val scope = rememberCoroutineScope()
    var approving by remember { mutableStateOf<Batch?>(null) }
    var paying by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf<Int?>(null) }
    var repeating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun download(again: Boolean) = scope.launch {
        message = when (val r = api.exportBatch(id, again)) { is ApiResult.Success -> save("orden-de-pago.csv", r.value); is ApiResult.Failure -> r.error.userMessage() }
        detail.reload()
    }
    StateBox(detail.loading, detail.error, onRetry = { detail.reload() }) {
        val d = detail.data ?: return@StateBox
        val b = d.batch
        Screen(b.name, "${batchStatus(b.status)} · ${formatCents(b.totalCents)}", actions = {
            Row2 {
                TextButton(onClick = onBack) { Text("Volver a las órdenes") }
                if (b.status == "DRAFT") Button(onClick = { approving = b }) { Text("Aprobar") }
                if (b.status == "APPROVED") {
                    Button(onClick = { if (b.exportedAt == null) download(false) else repeating = true }) { Text("Descargar para el banco") }
                    OutlinedButton(onClick = { paying = true }) { Text("Ya la pagué") }
                }
                if (b.status == "DRAFT" || b.status == "APPROVED") OutlinedButton(onClick = { scope.launch { message = api.cancelBatch(id).errorOrNull(); detail.reload() } }) { Text("Cancelar orden") }
            }
        }) {
            message?.let { Text(it) }
            GlassCard(Modifier.fillMaxWidth()) {
                d.items.forEach { i ->
                    GlassRow("${i.name} · ${formatCents(i.amountCents)}", "${i.bank} ${i.account} · ${i.concept} · ${itemStatus(i.status)}" + i.detail?.let { " · $it" }.orEmpty(), trailing = {
                        if ((b.status == "APPROVED" || b.status == "PAID") && i.status != "REJECTED") TextButton(onClick = { rejecting = i.line }) { Text("Rechazado") }
                    })
                }
            }
        }
        if (repeating) ConfirmDialog("Ya se descargó", "Esta orden ya se descargó el ${dateTime(b.exportedAt.orEmpty())}. Si ya la cargaste en el banco, cargarla otra vez paga dos veces.", "Descargar de nuevo", { repeating = false }) { download(true); null }
        approving?.let {
            ConfirmDialog("Aprobar la orden", "Son ${it.count} pagos por ${formatCents(it.totalCents)}. Revisa las cuentas antes de aprobar. Debe aprobarla una persona distinta de quien la preparó.", "Aprobar", { approving = null; detail.reload() }) { api.approveBatch(id).errorOrNull() }
        }
        if (paying) {
            var reference by remember { mutableStateOf("") }
            FormDialog("Confirmar el pago", "Guardar", reference.isNotBlank(), { paying = false; detail.reload() }, submit = { api.batchPaid(id, reference.trim()).errorOrNull() }) {
                Text("Confirma que pagaste en tu banco. Si alguno falló, márcalo después como rechazado.")
                Field("Comprobante del banco", reference, { reference = it })
            }
        }
        rejecting?.let { line ->
            var reason by remember { mutableStateOf("") }
            FormDialog("Pago rechazado", "Guardar", reason.isNotBlank(), { rejecting = null; detail.reload() }, submit = { api.rejectPayout(id, line, reason.trim()).errorOrNull() }) {
                Field("Motivo", reason, { reason = it })
            }
        }
    }
}
