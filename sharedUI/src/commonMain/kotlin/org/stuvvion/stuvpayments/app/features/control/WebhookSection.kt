package org.stuvvion.stuvpayments.app.features.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.WebhookDelivery
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

/** [onSecret] recibe el secreto cuando se crea el aviso: no se vuelve a mostrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WebhookSection(api: PaymentsApi, onSecret: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val webhook = rememberLoader(Unit) { api.webhook() }
    val deliveries = rememberLoader(Unit) { api.webhookDeliveries() }
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun reload() { webhook.reload(); deliveries.reload() }
    SectionTitle("Avisos de pago")
    Text("Cuando se paga o se devuelve un cobro, avisamos a tu sistema en la dirección que indiques. El aviso no lleva nombres ni correos.", style = MaterialTheme.typography.bodyMedium)
    StateBox(webhook.loading, webhook.error, onRetry = { reload() }) {
        val url = webhook.data?.url
        if (url == null) Button(onClick = { editing = true }) { Text("Configurar avisos") } else {
            Text(url)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { message = api.testWebhook().errorOrNull() ?: "Prueba en camino. Pulsa Actualizar en unos segundos"; deliveries.reload() } }) { Text("Enviar prueba") }
                OutlinedButton(onClick = { editing = true }) { Text("Cambiar dirección") }
                OutlinedButton(onClick = { deliveries.reload() }) { Text("Actualizar") }
                OutlinedButton(onClick = { removing = true }) { Text("Quitar", color = MaterialTheme.colorScheme.error) }
            }
        }
        message?.let { Text(it) }
    }
    if (!deliveries.data.isNullOrEmpty()) GlassCard(Modifier.fillMaxWidth()) {
        deliveries.data.orEmpty().forEach { d ->
            GlassRow(eventLabel(d.type), "${dateTime(d.createdAt)} · ${deliveryLabel(d)}", trailing = {
                if (webhook.data?.url != null && !d.pending) TextButton(onClick = { scope.launch { message = api.retryDelivery(d.id).errorOrNull(); deliveries.reload() } }) { Text("Reenviar") }
            })
        }
    }
    if (editing) {
        var url by remember { mutableStateOf(webhook.data?.url ?: "https://") }
        FormDialog("Avisos de pago", "Guardar", url.trim().startsWith("https://") && url.trim().length > 11, { editing = false; reload() },
            submit = { api.saveWebhook(url.trim()).let { r -> if (r is ApiResult.Success) r.value.secret?.let(onSecret); r.errorOrNull() } }) {
            Field("Dirección de tu sistema", url, { url = it }, hint = "Debe empezar con https://")
        }
    }
    if (removing) ConfirmDialog("Quitar los avisos", "Tu sistema dejará de enterarse de los pagos. Si los vuelves a configurar, el secreto será otro.", "Quitar", { removing = false; reload() }) { api.removeWebhook().errorOrNull() }
}

private fun eventLabel(type: String) = when (type) { "charge.paid" -> "Pago"; "charge.refunded" -> "Devolución"; "test" -> "Prueba"; else -> type }

internal fun deliveryLabel(d: WebhookDelivery): String {
    val answer = when (d.lastStatus) { null -> null; 0 -> "tu sistema no respondió"; else -> "tu sistema respondió ${d.lastStatus}" }
    return when { d.deliveredAt != null -> "Entregado"; d.pending && answer == null -> "Por enviar"; d.pending -> "Se volverá a intentar: $answer"; else -> "No entregado: ${answer ?: "se retiró la dirección"}" }
}
