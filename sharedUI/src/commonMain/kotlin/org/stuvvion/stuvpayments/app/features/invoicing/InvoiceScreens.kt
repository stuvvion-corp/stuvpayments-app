package org.stuvvion.stuvpayments.app.features.invoicing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import org.stuvvion.stuvpayments.app.core.http.ApiError
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.EmissionPoint
import org.stuvvion.stuvpayments.app.features.payments.Invoice
import org.stuvvion.stuvpayments.app.features.payments.InvoicingSettingsRequest
import org.stuvvion.stuvpayments.app.features.payments.Obligation
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.platform.rememberFileSaver
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.InfoRow
import org.stuvvion.stuvpayments.app.ui.Picker
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

internal fun invoiceLabel(i: Invoice): String = when {
    i.needsCreditNote && i.creditNoteStatus == "NOT_ALLOWED" -> "No admite nota de crédito"
    i.needsCreditNote -> "Nota de crédito rechazada"
    i.creditNote != null -> "Pago devuelto: ${i.creditNote}"
    i.creditNoteStatus != null || i.refunded && i.status == "AUTHORIZED" -> "Emitiendo la nota de crédito"
    else -> when (i.status) {
        "PENDING" -> "Por emitir"; "NEEDS_DATA" -> "Faltan datos"; "SENT" -> "Esperando al SRI"; "AUTHORIZED" -> "Autorizada"; "REJECTED" -> "Rechazada"; "CANCELLED" -> "No se emitió"; else -> i.status
    }
}

private fun explain(i: Invoice): String? = when {
    i.needsCreditNote && i.creditNoteStatus == "NOT_ALLOWED" -> "El pago se devolvió, pero el SRI no permite notas de crédito para facturas a consumidor final. Consulta con tu contador y anota aquí cómo se resolvió."
    i.needsCreditNote -> "El pago se devolvió y no se pudo emitir la nota de crédito." + i.creditNoteError?.let { " Motivo: $it" }.orEmpty()
    i.creditNote == null && i.creditNoteError != null -> "Facturación no ha aceptado la nota de crédito todavía (${i.creditNoteError}). Se sigue intentando."
    i.status == "NEEDS_DATA" -> "Desde $50.00 la factura debe llevar la identificación del cliente. Complétala y se emitirá sola."
    i.status == "REJECTED" -> "Corrige los datos y vuelve a emitirla." + i.lastError?.let { " Motivo: $it" }.orEmpty()
    i.status == "PENDING" && i.lastError != null -> "Facturación no la ha aceptado todavía (${i.lastError}). Se sigue intentando."
    i.status == "CANCELLED" -> "El pago se devolvió antes de emitirla."
    else -> null
}

/** Factura dentro del detalle de un cobro. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoiceSection(api: PaymentsApi, o: Obligation, isOwner: Boolean, canWrite: Boolean, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    val save = rememberFileSaver()
    // Sin factura (404) solo se muestran los datos para emitirla.
    val loader = rememberLoader(o) { api.invoice(o.id).let { if (it is ApiResult.Failure && it.error is ApiError.NotFound) null else it } }
    var editing by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val i = loader.data
    SectionTitle("Factura")
    StateBox(loader.loading, loader.error, onRetry = { loader.reload() }) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoRow("A nombre de", o.buyer?.let { "${it.name} · ${it.idNumber}" } ?: "Consumidor final")
                if (i != null) {
                    InfoRow("Estado", invoiceLabel(i))
                    i.totalCents?.let { InfoRow("Total facturado", formatCents(it)) }
                    i.authorizationNumber?.let { InfoRow("Autorización", it) }
                    explain(i)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        val editable = i == null && o.status in setOf("PENDING", "PAID") || i != null && !i.refunded && i.status in setOf("PENDING", "NEEDS_DATA", "REJECTED")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun download(name: String, load: suspend (String) -> ApiResult<ByteArray>) {
                scope.launch { message = when (val r = load(o.id)) { is ApiResult.Success -> save("$name-${o.reference.filter { it.isLetterOrDigit() || it == '-' }}.pdf", r.value); is ApiResult.Failure -> r.error.userMessage() } }
            }
            if (i?.hasPdf == true) OutlinedButton(onClick = { download("factura", api::invoicePdf) }) { Text("Guardar factura en PDF") }
            if (i?.hasCreditNotePdf == true) OutlinedButton(onClick = { download("nota-de-credito", api::creditNotePdf) }) { Text("Guardar nota de crédito en PDF") }
            if (isOwner && i?.needsCreditNote == true && i.creditNoteStatus == "REJECTED") Button(onClick = { scope.launch { message = api.retryCreditNote(o.id).errorOrNull(); loader.reload() } }) { Text("Emitir otra vez") }
            if (canWrite && editable) OutlinedButton(onClick = { editing = true }) { Text(if (i?.status == "REJECTED") "Corregir y emitir otra vez" else "Datos de la factura") }
            if (isOwner && i?.needsCreditNote == true) OutlinedButton(onClick = { noting = true }) { Text("Anotar cómo se resolvió") }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (editing) {
        val s = remember { BuyerState(o.buyer, o.payerName) }
        FormDialog("Datos de la factura", "Guardar", s.value != null, { editing = false; onChanged() }, submit = { api.setBuyer(o.id, s.value!!).errorOrNull() }) { BuyerFields(s) }
    }
    if (noting) {
        var number by remember { mutableStateOf("") }
        FormDialog("Cómo se resolvió", "Guardar", number.trim().length in 3..60, { noting = false; loader.reload() }, submit = { api.recordCreditNote(o.id, number.trim()).errorOrNull() }) {
            Text("Queda anotado y la factura deja de pedir atención. No emite ningún documento."); Field("Número o explicación breve", number, { number = it }, hint = "Ejemplo: 001-001-000000123", error = if (number.trim().length <= 60) null else "Máximo 60 caracteres")
        }
    }
}

@Composable
fun InvoicesScreen(api: PaymentsApi, isOwner: Boolean, onOpen: (String) -> Unit) {
    val pending = rememberLoader(Unit) { api.invoicesToReview() }
    Screen("Facturas", "Cada pago confirmado genera su factura electrónica. Aquí aparecen las que necesitan que alguien haga algo") {
        StateBox(pending.loading, pending.error, pending.data?.isEmpty() == true, "Ninguna factura necesita atención", onRetry = { pending.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                pending.data.orEmpty().forEach { i -> GlassRow("${i.payerName} · ${formatCents(i.amountCents)}", listOfNotNull(i.reference, explain(i)).joinToString(" · "), trailing = { Text(invoiceLabel(i)) }, onClick = { onOpen(i.obligationId) }) }
            }
        }
        if (isOwner) { InvoicingSettingsSection(api); IdentificationSection(api) }
    }
}

@Composable
private fun IdentificationSection(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val settings = rememberLoader(Unit) { api.chargeSettings() }
    var required by remember(settings.data) { mutableStateOf(settings.data?.requireBuyer == true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    SectionTitle("Identificación del cliente")
    StateBox(settings.loading, settings.error, onRetry = { settings.reload() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(required, enabled = !busy, onCheckedChange = { on -> busy = true; scope.launch { error = api.saveChargeSettings(on).errorOrNull(); if (error == null) required = on; busy = false } })
            Text("Pedir cédula, RUC o pasaporte en cada cobro nuevo")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Así ninguna factura sale a consumidor final, y si devuelves un pago se puede emitir su nota de crédito.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InvoicingSettingsSection(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val settings = rememberLoader(Unit) { api.invoicingSettings() }
    val available = settings.data?.available == true
    val points = rememberLoader(available) { if (available) api.emissionPoints() else null }
    var chosen by remember(settings.data, points.data) { mutableStateOf<EmissionPoint?>(points.data?.find { it.id == settings.data?.emissionPointId } ?: points.data?.singleOrNull()) }
    var enabled by remember(settings.data) { mutableStateOf(settings.data?.enabled == true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    SectionTitle("Configuración")
    StateBox(settings.loading, settings.error, onRetry = { settings.reload() }) {
        if (!available) return@StateBox Text("El servidor todavía no está conectado con STUVVION Facturación.", style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StateBox(points.loading, points.error?.let { "$it. Comprueba que tu organización tenga Facturación contratada" }, points.data?.isEmpty() == true, "Primero crea un punto de emisión en Facturación", onRetry = { points.reload() }) {
                Picker("Elige el punto de emisión", points.data.orEmpty(), chosen, { it.label }, { chosen = it })
                chosen?.let {
                    if (it.environment != 2) Text("Ese emisor está en el ambiente de pruebas del SRI: sus facturas no tienen validez.", style = MaterialTheme.typography.bodyMedium)
                    if (!it.hasCertificate) Text("Ese emisor no tiene un certificado de firma vigente. Cárgalo en Facturación.", color = MaterialTheme.colorScheme.error)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(enabled, { enabled = it }); Text("Facturar cada pago automáticamente") }
            message?.let { Text(it) }
            // Se puede apagar aunque Facturación no responda.
            val point = chosen?.id ?: settings.data?.emissionPointId
            Button(enabled = !busy && point != null, onClick = {
                busy = true
                scope.launch {
                    val r = api.saveInvoicingSettings(InvoicingSettingsRequest(enabled, point!!))
                    message = r.errorOrNull() ?: if (enabled) "Se facturará cada pago desde ahora" else "Los próximos pagos no se facturarán"
                    busy = false
                }
            }) { Text(if (busy) "Guardando…" else "Guardar") }
        }
    }
}
