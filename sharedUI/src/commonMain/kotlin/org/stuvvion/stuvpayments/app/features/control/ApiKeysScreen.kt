package org.stuvvion.stuvpayments.app.features.control

import org.stuvvion.stuvpayments.app.ui.wideDialog
import org.stuvvion.stuvpayments.app.ui.WideDialogProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.features.payments.ApiKey
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

@Suppress("DEPRECATION") // LocalClipboard aún no tiene API común para texto
@Composable
fun ApiKeysScreen(api: PaymentsApi) {
    val keys = rememberLoader(Unit) { api.apiKeys() }
    val clipboard = LocalClipboardManager.current
    var naming by remember { mutableStateOf(false) }
    var webhookSecret by remember { mutableStateOf<String?>(null) }
    var secret by remember { mutableStateOf<String?>(null) }
    var revoking by remember { mutableStateOf<ApiKey?>(null) }
    Screen("Conexiones", "Claves para que otro sistema de tu organización cree y consulte cobros, y avisos cuando se pagan", actions = { Button(onClick = { naming = true }) { Text("Crear clave") } }) {
        StateBox(keys.loading, keys.error, keys.data?.isEmpty() == true, "Ningún sistema conectado", onRetry = { keys.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                keys.data.orEmpty().forEach { k ->
                    GlassRow(k.name, "${k.prefix}… · Creada ${dateTime(k.createdAt)}" + if (k.canRecordPayments) " · Puede registrar pagos" else "", trailing = { if (k.revokedAt == null) TextButton(onClick = { revoking = k }) { Text("Revocar") } else Text("Revocada") })
                }
            }
        }
        WebhookSection(api) { webhookSecret = it }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        var payments by remember { mutableStateOf(false) }
        FormDialog("Crear clave", "Crear", name.trim().length in 3..60, { naming = false; keys.reload() }, submit = { api.createApiKey(name, payments).let { if (it is ApiResult.Success) secret = it.value.secret; it.errorOrNull() } }) {
            Field("Qué sistema la usará", name, { name = it }, hint = "Ejemplo: Sistema de recaudación")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(payments, { payments = it }); Text("Puede registrar pagos en efectivo o transferencia") }
        }
    }
    secret?.let { s -> SecretDialog("Copia la clave ahora", s, "No se volverá a mostrar. Guárdala como una contraseña.") { clipboard.setText(AnnotatedString(s)); secret = null } }
    webhookSecret?.let { s -> SecretDialog("Copia el secreto ahora", s, "No se volverá a mostrar. Con él, tu sistema comprueba que cada aviso viene de nosotros.") { clipboard.setText(AnnotatedString(s)); webhookSecret = null } }
    revoking?.let { k -> ConfirmDialog("Revocar ${k.name}", "Ese sistema dejará de conectarse de inmediato. No se puede deshacer.", "Revocar", { revoking = null; keys.reload() }) { api.revokeApiKey(k.id).errorOrNull() } }
}

@Composable
private fun SecretDialog(title: String, secret: String, note: String, onCopy: () -> Unit) = AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
    onDismissRequest = {}, title = { Text(title) }, text = { SelectionContainer { Text("$secret\n\n$note") } }, confirmButton = { Button(onClick = onCopy) { Text("Copiar y cerrar") } },
)
