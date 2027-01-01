package org.stuvvion.stuvpayments.app.features.payments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.io.encoding.Base64
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.assistant.ReminderDialog
import org.stuvvion.stuvpayments.app.features.claims.ClaimSection
import org.stuvvion.stuvpayments.app.features.invoicing.BuyerFields
import org.stuvvion.stuvpayments.app.features.invoicing.BuyerState
import org.stuvvion.stuvpayments.app.features.invoicing.InvoiceSection
import org.stuvvion.stuvpayments.app.features.points.QrDialog
import org.stuvvion.stuvpayments.app.platform.Receipt
import org.stuvvion.stuvpayments.app.platform.rememberFilePicker
import org.stuvvion.stuvpayments.app.platform.rememberPrinter
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.InfoRow
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.StatusChip
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.ui.statusLabel

private const val PAGE = 50

@Composable
fun ObligationRow(o: Obligation, onOpen: () -> Unit) =
    GlassRow("${o.payerName} · ${formatCents(o.amountCents)}", "${o.reference} · ${o.concept} · ${dateTime(o.createdAt)}", trailing = { StatusChip(o.status) }, onClick = onOpen)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObligationsScreen(api: PaymentsApi, canWrite: Boolean, onNew: () -> Unit, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    val first = rememberLoader(status) { api.obligations(status, limit = PAGE) }
    var more by remember(first.data) { mutableStateOf(emptyList<Obligation>()) }
    var done by remember(first.data) { mutableStateOf((first.data?.size ?: 0) < PAGE) }
    var error by remember(first.data) { mutableStateOf<String?>(null) }
    val all = first.data.orEmpty() + more
    var imported by remember { mutableStateOf<String?>(null) }
    val pick = rememberFilePicker(listOf("csv")) { file ->
        imported = "Cargando…"
        scope.launch {
            imported = when (val r = api.importCharges(file.bytes)) {
                is ApiResult.Success -> "Cobros cargados: ${r.value.accepted}." + r.value.failed.take(10).joinToString("") { "\nLínea ${it.line}: ${it.reason}" } +
                    if (r.value.failed.size > 10) "\nY ${r.value.failed.size - 10} líneas más con errores." else ""
                is ApiResult.Failure -> r.error.userMessage()
            }
            first.reload()
        }
    }
    Screen("Cobros", actions = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canWrite) Button(onClick = onNew) { Text("Nuevo cobro") }
            if (canWrite) OutlinedButton(onClick = pick) { Text("Cargar archivo") }
            for (s in listOf(null, "PENDING", "PAID", "CANCELLED", "REFUNDED")) FilterChip(status == s, { status = s }, { Text(s?.let(::statusLabel) ?: "Todos") })
        }
    }) {
        imported?.let { Text(it) }
        if (canWrite) Text("Archivo CSV con las columnas: referencia, nombre, correo, concepto, valor, iva y, si quieres, vence (AAAA-MM-DD).", style = MaterialTheme.typography.bodySmall)
        StateBox(first.loading, first.error, all.isEmpty(), "No hay cobros con este filtro", onRetry = { first.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) { all.forEach { ObligationRow(it) { onOpen(it.id) } } }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!done) OutlinedButton(onClick = {
                scope.launch {
                    when (val r = api.obligations(status, all.last().id, PAGE)) {
                        is ApiResult.Success -> { more = more + r.value; done = r.value.size < PAGE; error = null }
                        is ApiResult.Failure -> error = r.error.userMessage()
                    }
                }
            }) { Text("Ver más") }
        }
    }
}

private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

@Composable
fun NewObligationScreen(api: PaymentsApi, onCreated: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var concept by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var vat by remember { mutableStateOf("15") }
    var due by remember { mutableStateOf("") }
    // Si no se puede consultar, el servidor lo comprueba igual al crear el cobro.
    val required = rememberLoader(Unit) { api.chargeSettings() }.data?.requireBuyer == true
    var wantsBuyer by remember { mutableStateOf(false) }
    val billed = required || wantsBuyer
    val buyer = remember { BuyerState(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val cents = parseCents(amount)
    val rate = vat.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it < 100 }
    val emailOk = EMAIL.matches(email.trim())
    val dueOk = due.isBlank() || DATE.matches(due.trim())
    val ready = name.isNotBlank() && emailOk && concept.isNotBlank() && reference.isNotBlank() && cents != null && rate != null && dueOk && (!billed || buyer.value != null)
    // Mismos datos, misma clave: reintentar tras un corte no crea otro cobro.
    val key = remember(name, email, concept, reference, amount, vat, due, billed, buyer.value) { PaymentsApi.newKey() }

    Screen("Nuevo cobro", "Se crea un enlace para que la persona pague con tarjeta") {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Quién paga", name, { name = it })
            Field("Correo", email, { email = it }, error = if (emailOk) null else "Escribe un correo completo")
            Field("Concepto", concept, { concept = it })
            Field("Referencia", reference, { reference = it }, hint = "Tu número de factura, contrato o cuota. No se puede repetir")
            Field("Total en dólares, con IVA incluido", amount, { amount = it }, error = if (cents == null) "Ejemplo: 115,00" else null)
            Field("IVA (%)", vat, { vat = it }, error = if (rate == null) "Entre 0 y 99" else null)
            if (required) Text("Tu organización pide identificar al cliente en cada cobro.", style = MaterialTheme.typography.bodySmall)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(wantsBuyer, { wantsBuyer = it }); Text("Factura con datos del cliente") }
            if (billed) BuyerFields(buyer) else if (cents != null && cents >= 5_000) Text("Desde $50.00 la factura electrónica debe identificar al cliente. También puedes completarlo después.", style = MaterialTheme.typography.bodySmall)
            Field("Fecha de vencimiento (opcional)", due, { due = it }, error = if (dueOk) null else "Usa el formato AAAA-MM-DD", hint = "AAAA-MM-DD")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = ready && !busy, onClick = {
                busy = true
                scope.launch {
                    val body = NewObligation(reference.trim(), name.trim(), email.trim(), concept.trim(), cents!!, rate!!, due.trim().ifEmpty { null }, if (billed) buyer.value else null)
                    when (val r = api.create(key, body)) {
                        is ApiResult.Success -> onCreated(r.value.id)
                        is ApiResult.Failure -> { error = r.error.userMessage(); busy = false }
                    }
                }
            }) { Text(if (busy) "Creando…" else "Crear cobro") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Suppress("DEPRECATION") // LocalClipboard aún no tiene API común para texto
@Composable
fun ObligationDetailScreen(api: PaymentsApi, id: String, isOwner: Boolean, canWrite: Boolean, canCollect: Boolean) {
    val detail = rememberLoader(id) { api.obligation(id) }
    val signatures = rememberLoader(id) { api.signatures(id) }
    val reminders = rememberLoader(id) { api.reminders(id) }
    val clipboard = LocalClipboardManager.current
    val browser = LocalUriHandler.current
    val printer = rememberPrinter()
    val scope = rememberCoroutineScope()
    var showingQr by remember { mutableStateOf(false) }
    var correcting by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    var reminding by remember { mutableStateOf(false) }
    var signing by remember { mutableStateOf(false) }
    var collecting by remember { mutableStateOf(false) }
    var refunding by remember { mutableStateOf<Payment?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    StateBox(detail.loading, detail.error, onRetry = { detail.reload() }) {
        val d = detail.data ?: return@StateBox
        val o = d.obligation
        Screen(formatCents(o.amountCents), "${o.payerName} · ${o.reference}") {
            StatusChip(o.status)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (o.status == "PENDING") {
                    Button(onClick = { clipboard.setText(AnnotatedString(o.paymentUrl)); message = "Enlace copiado" }) { Text("Copiar enlace de pago") }
                    OutlinedButton(onClick = { browser.openUri(o.paymentUrl) }) { Text("Abrir página") }
                    OutlinedButton(onClick = { showingQr = true }) { Text("Mostrar QR") }
                    if (canCollect) OutlinedButton(onClick = { collecting = true }) { Text("Registrar pago en caja") }
                    if (canWrite) OutlinedButton(onClick = { reminding = true }) { Text("Recordatorio") }
                }
                if (canWrite) OutlinedButton(onClick = { signing = true }) { Text("Pedir firma") }
                if (isOwner && o.payerEmail.isNotEmpty()) OutlinedButton(onClick = { correcting = true }) { Text("Corregir datos") }
                OutlinedButton(onClick = { scope.launch { message = printer(receipt(d, signatures.data?.lastOrNull())) } }) { Text("Imprimir") }
                OutlinedButton(onClick = { detail.reload(); signatures.reload(); reminders.reload() }) { Text("Actualizar") }
                if (isOwner && o.status == "PENDING") OutlinedButton(onClick = { cancelling = true }) { Text("Anular", color = MaterialTheme.colorScheme.error) }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InfoRow("Concepto", o.concept); InfoRow("Correo", o.payerEmail.ifEmpty { "Eliminado" }); InfoRow("IVA incluido", "${o.vatPercent.toString().removeSuffix(".0")} %")
                    InfoRow("Vence", o.dueDate ?: "Sin fecha"); InfoRow("Creado", dateTime(o.createdAt))
                }
            }
            SectionTitle("Pagos")
            if (d.payments.isEmpty()) Text("Todavía no hay pagos. El estado cambia solo cuando la pasarela confirma.", style = MaterialTheme.typography.bodyMedium)
            else GlassCard(Modifier.fillMaxWidth()) {
                d.payments.forEach { p ->
                    val card = p.channel == "CARD"
                    val bank = when { !card -> p.authorizationCode?.let { " · Recibo $it" }.orEmpty(); p.refundRequestedAt != null -> " · Devolución pedida, esperando a la pasarela"; p.settledAt != null -> " · Abonado ${formatCents(p.netCents ?: 0)}"; else -> " · Sin abonar" }
                    GlassRow("${formatCents(p.amountCents)} · ${if (card) p.providerTransaction else statusLabel(p.channel)}", dateTime(p.approvedAt) + (if (p.status == "APPROVED") bank else "") + if (p.excess) " · Pago de más: hay que devolverlo" else "",
                        trailing = { Row2 { if (isOwner && p.status == "APPROVED") TextButton(onClick = { refunding = p }) { Text("Devolver") }; StatusChip(p.status) } })
                }
            }
            InvoiceSection(api, o, isOwner, canWrite) { detail.reload() }
            if (!reminders.data.isNullOrEmpty()) {
                SectionTitle("Recordatorios")
                GlassCard(Modifier.fillMaxWidth()) { reminders.data.orEmpty().forEach { GlassRow(it.recipient.ifEmpty { "Correo eliminado" }, "${dateTime(it.createdAt)} · ${if (it.automatic) "Automático" else "Enviado por una persona"}", trailing = { StatusChip(it.status) }) } }
            }
            ClaimSection(api, id, o.payerName, o.payerEmail, canWrite)
            SectionTitle("Firmas del cliente")
            StateBox(signatures.loading, signatures.error, signatures.data?.isEmpty() == true, "Sin firmas", onRetry = { signatures.reload() }) {
                GlassCard(Modifier.fillMaxWidth()) { signatures.data.orEmpty().forEach { GlassRow("${it.signerName} · ${it.signerDocument}", "${dateTime(it.capturedAt)} · ${it.statement}") } }
            }
            Text("Es una firma manuscrita tomada en pantalla. No equivale a una firma electrónica con certificado.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Normal)
        }
        if (showingQr) QrDialog("Pago con tarjeta", formatCents(o.amountCents), listOf("Concepto" to o.concept, "Referencia" to o.reference), o.paymentUrl, "Escanea con la cámara de tu teléfono para pagar.") { showingQr = false }
        if (correcting) CorrectionDialog(api, o) { correcting = false; detail.reload() }
        if (cancelling) ConfirmDialog("Anular cobro", "El enlace dejará de servir. No se puede deshacer.", "Anular cobro", { cancelling = false; detail.reload() }) { api.cancel(id).errorOrNull() }
        if (collecting) DirectPaymentDialog(api, o) { collecting = false; detail.reload() }
        refunding?.let { p ->
            val text = if (p.channel == "CARD") "Se devolverán ${formatCents(p.amountCents)} a la tarjeta con la que se pagó. No se puede deshacer." else "Se anotará que devolviste ${formatCents(p.amountCents)}. El dinero lo entregas tú: aquí no se transfiere nada."
            val warning = if (o.buyer == null) "\n\nSi este pago ya se facturó, fue a consumidor final: el SRI no permite corregir esas facturas con nota de crédito. Consulta con tu contador antes de devolverlo." else ""
            ConfirmDialog("Devolver el pago", text + warning, "Devolver", { refunding = null; detail.reload() }) {
                val r = api.refund(p.id)
                if (r is ApiResult.Success) message = if (r.value.status == "REVERSED") "Pago devuelto" else "Devolución pedida. Se confirmará cuando la pasarela avise"
                r.errorOrNull()
            }
        }
        if (reminding) ReminderDialog(api, id, o.payerEmail) { sent -> reminding = false; if (sent) { message = "Recordatorio enviado"; reminders.reload() } }
        if (signing) SignatureDialog(api, id) { saved -> signing = false; if (saved) signatures.reload() }
    }
}

@Composable
private fun CorrectionDialog(api: PaymentsApi, o: Obligation, onClose: () -> Unit) {
    var name by remember { mutableStateOf(o.payerName) }
    var email by remember { mutableStateOf(o.payerEmail) }
    FormDialog("Corregir datos", "Guardar", name.isNotBlank() && email.isNotBlank(), onClose, submit = { api.correctPayer(o.id, name.trim(), email.trim()).errorOrNull() }) {
        Field("Nombre", name, { name = it })
        Field("Correo", email, { email = it })
        Text("Las facturas ya emitidas no cambian.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DirectPaymentDialog(api: PaymentsApi, o: Obligation, onClose: () -> Unit) {
    var channel by remember { mutableStateOf("CASH") }
    var receipt by remember { mutableStateOf("") }
    FormDialog("Registrar pago en caja", "Ya cobré ${formatCents(o.amountCents)}", true, onClose, submit = { api.recordPayment(o.id, DirectPayment(channel, o.amountCents, receipt.trim().ifEmpty { null })).errorOrNull() }) {
        Text("Para lo que cobras tú, sin pasarela. El enlace de pago dejará de servir.")
        Row2 { for (c in listOf("CASH", "TRANSFER", "OTHER")) FilterChip(channel == c, { channel = c }, { Text(statusLabel(c)) }) }
        Field("Número de recibo o transferencia (opcional)", receipt, { receipt = it })
    }
}

internal fun receipt(d: ObligationDetail, signature: Signature?): Receipt {
    val o = d.obligation
    val paid = d.payments.lastOrNull { it.status == "APPROVED" && !it.excess }
    return Receipt(
        title = if (o.status == "PAID") "Comprobante de pago" else "Detalle de cobro", total = formatCents(o.amountCents),
        rows = buildList {
            add("Cliente" to o.payerName); add("Concepto" to o.concept); add("Referencia" to o.reference); add("Estado" to statusLabel(o.status)); add("IVA incluido" to "${o.vatPercent.toString().removeSuffix(".0")} %")
            if (paid != null) { add("Fecha de pago" to dateTime(paid.approvedAt)); add("Medio de pago" to statusLabel(paid.channel)); add("Transacción" to paid.providerTransaction)
                paid.authorizationCode?.let { add((if (paid.channel == "CARD") "Autorización" else "Recibo") to it) }; add("Recargo por el pago" to formatCents(0)) }
        },
        note = "Este documento no es una factura.", signature = signature?.let { Base64.Default.decode(it.image) }, signedBy = signature?.let { "${it.signerName} · ${it.signerDocument}" },
    )
}
