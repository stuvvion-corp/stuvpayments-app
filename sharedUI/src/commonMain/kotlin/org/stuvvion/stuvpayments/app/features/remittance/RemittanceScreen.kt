package org.stuvvion.stuvpayments.app.features.remittance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import org.stuvvion.stuvpayments.app.features.payments.Beneficiary
import org.stuvvion.stuvpayments.app.features.payments.BeneficiaryRequest
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.QuoteRequest
import org.stuvvion.stuvpayments.app.features.payments.RemittanceQuote
import org.stuvvion.stuvpayments.app.features.payments.Transfer
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.features.payments.parseCents
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Picker
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

private fun transferStatus(s: String) = when (s) {
    "CREATED" -> "Creada"; "SENT" -> "Enviada"; "IN_TRANSIT" -> "En camino"; "PAID_OUT" -> "Entregada"; "REJECTED" -> "Rechazada"; "CANCELLED" -> "Cancelada"
    else -> s
}

private fun open(t: Transfer) = t.status !in listOf("PAID_OUT", "REJECTED", "CANCELLED")

/** Remesas. Solo aparece si el servidor tiene un operador conectado. */
@Composable
fun RemittanceScreen(api: PaymentsApi, simulated: Boolean) {
    val transfers = rememberLoader(Unit) { api.transfers() }
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Screen("Remesas", if (simulated) "SIMULACIÓN: no se envía ni se recibe dinero." else null, actions = {
        Row2 {
            Button(onClick = { creating = true }) { Text("Nueva remesa") }
            TextButton(onClick = { adding = true }) { Text("Nuevo beneficiario") }
        }
    }) {
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        StateBox(transfers.loading, transfers.error, transfers.data?.isEmpty() == true, "Todavía no hay remesas", onRetry = { transfers.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                transfers.data.orEmpty().forEach { t ->
                    val way = if (t.quote.direction == "SEND") "Envío a" else "Recepción de"
                    GlassRow("$way ${t.beneficiary.name} · ${formatCents(t.quote.amountCents)}", "${transferStatus(t.status)} · ${t.beneficiary.country} · " + t.events.joinToString(" → ") { "${transferStatus(it.status)} ${dateTime(it.at)}" }, trailing = {
                        if (open(t)) Row2 {
                            TextButton(onClick = { scope.launch { message = api.refreshTransfer(t.id).errorOrNull(); transfers.reload() } }) { Text("Actualizar") }
                            TextButton(onClick = { scope.launch { message = api.cancelTransfer(t.id).errorOrNull(); transfers.reload() } }) { Text("Cancelar remesa") }
                        }
                    })
                }
            }
        }
    }
    if (adding) BeneficiaryDialog(api) { adding = false }
    if (creating) RemittanceDialog(api) { creating = false; transfers.reload() }
}

@Composable
private fun BeneficiaryDialog(api: PaymentsApi, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var document by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf(false) }
    val ready = name.isNotBlank() && country.trim().length == 2 && document.isNotBlank() && (!bank || account.isNotBlank())
    FormDialog("Nuevo beneficiario", "Guardar", ready, onClose, submit = {
        api.addBeneficiary(BeneficiaryRequest(name.trim(), country.trim(), if (bank) "BANK_ACCOUNT" else "CASH_PICKUP", document.trim(), account.trim().ifEmpty { null })).errorOrNull()
    }) {
        Field("Nombre", name, { name = it })
        Field("País (dos letras, ej. ES)", country, { country = it })
        Field("Documento de identidad", document, { document = it })
        Row2 { FilterChip(!bank, { bank = false }, { Text("Retiro en efectivo") }); FilterChip(bank, { bank = true }, { Text("Depósito en cuenta") }) }
        if (bank) Field("Número de cuenta", account, { account = it })
    }
}

/** Primero cotiza y muestra lo que llegará; recién al confirmar envía. */
@Composable
private fun RemittanceDialog(api: PaymentsApi, onClose: () -> Unit) {
    val beneficiaries = rememberLoader(Unit) { api.beneficiaries() }
    var beneficiary by remember { mutableStateOf<Beneficiary?>(null) }
    var direction by remember { mutableStateOf("SEND") }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("USD") }
    var quote by remember { mutableStateOf<RemittanceQuote?>(null) }
    val cents = parseCents(amount)
    val q = quote
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog("Nueva remesa", "Confirmar y enviar", q != null, onClose, submit = { api.sendRemittance(quote!!.id).errorOrNull() }) {
        if (beneficiaries.data?.isEmpty() == true) Text("Primero agrega un beneficiario.")
        Picker("Beneficiario", beneficiaries.data.orEmpty(), beneficiary, { "${it.name} · ${it.country}" }, { beneficiary = it; quote = null })
        Row2 { FilterChip(direction == "SEND", { direction = "SEND"; quote = null }, { Text("Enviar") }); FilterChip(direction == "RECEIVE", { direction = "RECEIVE"; quote = null }, { Text("Recibir") }) }
        Field("Valor en US$", amount, { amount = it; quote = null })
        Field("Moneda de entrega", currency, { currency = it; quote = null })
        TextButton(enabled = beneficiary != null && cents != null, onClick = {
            scope.launch {
                when (val r = api.quote(QuoteRequest(beneficiary!!.id, direction, cents!!, currency.trim()))) {
                    is ApiResult.Success -> { quote = r.value; error = null }
                    is ApiResult.Failure -> error = r.errorOrNull()
                }
            }
        }) { Text("Cotizar") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (q != null) Text("Comisión ${formatCents(q.feeCents)} · cambio ${q.rate} · llegan ${q.receiveAmount} ${q.currency}")
    }
}
