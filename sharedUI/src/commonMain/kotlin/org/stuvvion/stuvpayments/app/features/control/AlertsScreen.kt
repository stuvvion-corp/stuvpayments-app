package org.stuvvion.stuvpayments.app.features.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.features.payments.ActivityAlert
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

private fun describe(a: ActivityAlert) = when (a.kind) {
    "REFUNDS" -> "Devolvió ${a.count} pagos"
    "CANCELLATIONS" -> "Anuló ${a.count} cobros"
    "DENIED" -> "Intentó ${a.count} veces algo que no tiene permitido"
    "DOWNLOADS" -> "Descargó ${a.count} reportes"
    "MANY_IPS" -> "Trabajó desde ${a.count} direcciones de internet distintas"
    "ERASURES" -> "Eliminó datos personales ${a.count} veces"
    else -> "${a.kind}: ${a.count}"
}

@Composable
fun AlertsScreen(api: PaymentsApi, isOwner: Boolean) {
    val list = rememberLoader(Unit) { api.alerts() }
    var reviewing by remember { mutableStateOf<ActivityAlert?>(null) }
    val (reviewed, open) = list.data.orEmpty().partition { it.reviewedAt != null }
    Screen("Alertas", "Actividad poco común de una persona o conexión en un mismo día. Solo avisa, no bloquea a nadie") {
        StateBox(list.loading, list.error, open.isEmpty(), "Nada por revisar", onRetry = { list.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                open.forEach { a -> GlassRow(describe(a), "${a.who} · ${a.day}", trailing = { if (isOwner) TextButton(onClick = { reviewing = a }) { Text("Revisar") } }) }
            }
        }
        if (reviewed.isNotEmpty()) {
            SectionTitle("Revisadas")
            GlassCard(Modifier.fillMaxWidth()) { reviewed.forEach { a -> GlassRow(describe(a), "${a.who} · ${a.day} · Revisada ${dateTime(a.reviewedAt)}: ${a.note.orEmpty()}") } }
        }
        if (isOwner) AlertEmail(api)
    }
    reviewing?.let { a ->
        var note by remember(a.id) { mutableStateOf("") }
        FormDialog("Revisar alerta", "Marcar como revisada", note.trim().length in 5..500, { reviewing = null; list.reload() }, submit = { api.reviewAlert(a.id, note).errorOrNull() }) {
            Text("${a.who}: ${describe(a).replaceFirstChar { it.lowercase() }} el ${a.day}. El detalle está en la Bitácora.")
            Field("Qué encontraste", note, { note = it }, hint = "Si la cuenta de ese día llega al doble, la alerta se abre de nuevo")
        }
    }
}

@Composable
private fun AlertEmail(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val settings = rememberLoader(Unit) { api.alertSettings() }
    var email by remember(settings.data) { mutableStateOf(settings.data?.email.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    SectionTitle("Aviso por correo")
    StateBox(settings.loading, settings.error, onRetry = { settings.reload() }) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.data?.available == false) Text("El servidor aún no tiene correo configurado: por ahora las alertas solo se ven aquí.", color = MaterialTheme.colorScheme.error)
            Field("Correo para las alertas", email, { email = it }, hint = "Vacío: solo se ven aquí")
            message?.let { Text(it) }
            Button(onClick = { scope.launch { message = api.saveAlertEmail(email).errorOrNull() ?: "Guardado" } }) { Text("Guardar correo") }
        }
    }
}

/** Disponibilidad del servicio por mes, medida desde dentro. */
@Composable
fun AvailabilitySection(api: PaymentsApi) {
    val months = rememberLoader(Unit) { api.availability() }
    SectionTitle("Disponibilidad del servicio")
    StateBox(months.loading, months.error, months.data?.isEmpty() == true, "Aún no hay mediciones", onRetry = { months.reload() }) {
        GlassCard(Modifier.fillMaxWidth()) {
            months.data.orEmpty().forEach { m ->
                val last = m.outages.firstOrNull()
                GlassRow(m.month, if (last == null) "Sin interrupciones" else "${m.outages.size} ${if (m.outages.size == 1) "interrupción" else "interrupciones"}, ${downtime(m.downSeconds)} en total. Última: ${dateTime(last.from)}", trailing = { Text("${m.percent} %") })
            }
        }
        Text("La mide el propio servidor e incluye las paradas por actualización. No ve los fallos de internet ni del dominio.", style = MaterialTheme.typography.bodySmall)
    }
}

internal fun downtime(seconds: Long): String = when {
    seconds < 60 -> "$seconds s"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
}
