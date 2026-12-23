package org.stuvvion.stuvpayments.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.ReminderRule
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

/** "-3, 0, 7" a días; null si algo no es un número entero. */
internal fun parseDays(text: String): List<Int>? = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { it.removePrefix("+").toIntOrNull() ?: return null }.takeIf { it.isNotEmpty() }

@Composable
fun ReminderRuleScreen(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val rule = rememberLoader(Unit) { api.reminderRule() }
    val saved = rule.data
    var enabled by remember(saved) { mutableStateOf(saved?.enabled ?: false) }
    var days by remember(saved) { mutableStateOf(saved?.days.orEmpty().joinToString(", ")) }
    var replyTo by remember(saved) { mutableStateOf(saved?.replyTo.orEmpty()) }
    var subject by remember(saved) { mutableStateOf(saved?.subject.orEmpty()) }
    var body by remember(saved) { mutableStateOf(saved?.body.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val parsed = parseDays(days)

    Screen("Recordatorios automáticos", "Un correo a quien debe, con su enlace de pago. Se detienen solos cuando paga") {
        StateBox(rule.loading, rule.error, onRetry = { rule.reload() }) {
            Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (saved?.available == false) Text("El envío de correos todavía no está configurado en el servidor.", color = MaterialTheme.colorScheme.error)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(enabled, { enabled = it }); Text("Enviar recordatorios") }
                Field("Días", days, { days = it }, error = if (parsed == null) "Números separados por comas. Ejemplo: -3, 0, 7" else null, hint = "Respecto al vencimiento: -3 es tres días antes, 0 el mismo día y 7 una semana después")
                Field("Correo para respuestas", replyTo, { replyTo = it })
                Field("Asunto", subject, { subject = it })
                OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("Mensaje") }, minLines = 8)
                Text("Se completan solos: {nombre}, {concepto}, {referencia}, {importe}, {vencimiento}, {comercio} y {enlace}. Se envían de 9:00 a 19:00, hora de Ecuador.", style = MaterialTheme.typography.bodySmall)
                message?.let { Text(it) }
                Button(enabled = !busy && parsed != null, onClick = {
                    busy = true
                    scope.launch {
                        val e = api.saveReminderRule(ReminderRule(enabled, parsed!!, replyTo.trim(), subject, body)).errorOrNull()
                        message = e ?: "Guardado"
                        busy = false
                    }
                }) { Text(if (busy) "Guardando…" else "Guardar") }
            }
        }
    }
}
