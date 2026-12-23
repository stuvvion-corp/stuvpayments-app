package org.stuvvion.stuvpayments.app.features.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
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
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.CollectionCalendar
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.platform.rememberFileSaver
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import org.stuvvion.stuvpayments.app.ui.statusLabel
import org.stuvvion.stuvpayments.app.ui.today

private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

/** Fechas separadas por comas; null si alguna está mal escrita. */
internal fun parseDates(text: String): List<String>? = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.takeIf { all -> all.all(DATE::matches) }

/** Período y botones de descarga. [content] recibe el último período válido. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Period(api: PaymentsApi, downloads: List<Pair<String, String>>, content: @Composable (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    val save = rememberFileSaver()
    var from by remember { mutableStateOf(today().take(8) + "01") }
    var to by remember { mutableStateOf(today()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = DATE.matches(from) && DATE.matches(to) && from <= to
    var shown by remember { mutableStateOf(from to to) }
    if (valid && shown != from to to) shown = from to to
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Field("Desde", from, { from = it.trim() }, Modifier.width(170.dp), error = if (DATE.matches(from)) null else "AAAA-MM-DD")
        Field("Hasta", to, { to = it.trim() }, Modifier.width(170.dp), error = if (!DATE.matches(to)) "AAAA-MM-DD" else if (from > to) "Antes de Desde" else null)
        for ((file, label) in downloads) OutlinedButton(enabled = valid && !busy, onClick = {
            busy = true
            scope.launch {
                error = when (val r = api.report(file, from, to)) {
                    is ApiResult.Success -> save("${label.lowercase().replace(' ', '-')}-$from-$to.csv", r.value)
                    is ApiResult.Failure -> r.error.userMessage()
                }
                busy = false
            }
        }) { Text(if (busy) "Descargando…" else "Descargar $label") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    content(shown.first, shown.second)
}

@Composable
fun ReportsScreen(api: PaymentsApi, isOwner: Boolean) {
    Screen("Cierre y reportes", "Lo cobrado y lo devuelto por día contable. Los archivos se abren con Excel") {
        Period(api, listOf("payments.csv" to "Pagos", "daily.csv" to "Cierre diario")) { from, to ->
            val days = rememberLoader(from to to) { api.daily(from, to) }
            StateBox(days.loading, days.error, days.data?.isEmpty() == true, "Sin pagos en este período", onRetry = { days.reload() }) {
                GlassCard(Modifier.fillMaxWidth()) {
                    days.data.orEmpty().forEach { d ->
                        val refunds = if (d.refundCount > 0) " · Devuelto ${formatCents(d.refundCents)} (${d.refundCount})" else ""
                        val bank = if (d.channel == "CARD" && d.count > 0) " · Abonados ${d.settledCount} de ${d.count}: ${formatCents(d.netCents)}" else ""
                        GlassRow("${d.day} · ${statusLabel(d.channel)}", "${d.count} pagos$refunds$bank", trailing = { Text(formatCents(d.grossCents)) })
                    }
                }
            }
        }
        AvailabilitySection(api)
        if (isOwner) CalendarSettings(api)
    }
}

@Composable
private fun CalendarSettings(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val calendar = rememberLoader(Unit) { api.calendar() }
    val saved = calendar.data
    var cutoff by remember(saved) { mutableStateOf(saved?.cutoff?.take(5).orEmpty()) }
    var weekends by remember(saved) { mutableStateOf(saved?.skipWeekends ?: false) }
    var holidays by remember(saved) { mutableStateOf(saved?.holidays.orEmpty().joinToString(", ")) }
    var message by remember { mutableStateOf<String?>(null) }
    val timeOk = cutoff.isBlank() || TIME.matches(cutoff.trim())
    val dates = parseDates(holidays)
    SectionTitle("Hora de corte")
    StateBox(calendar.loading, calendar.error, onRetry = { calendar.reload() }) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Hora de corte", cutoff, { cutoff = it }, error = if (timeOk) null else "Ejemplo: 17:00", hint = "Lo cobrado desde esa hora cuenta para el día siguiente. Vacía: medianoche")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(weekends, { weekends = it }); Text("Pasar lo del fin de semana al siguiente día hábil") }
            Field("Feriados", holidays, { holidays = it }, error = if (dates == null) "Fechas AAAA-MM-DD separadas por comas" else null, hint = "Ejemplo: 2027-01-01, 2027-02-08")
            Text("Vale para lo que se cobre desde ahora. Lo ya registrado no cambia de día.", style = MaterialTheme.typography.bodySmall)
            message?.let { Text(it) }
            Button(enabled = timeOk && dates != null, onClick = {
                scope.launch { message = api.saveCalendar(CollectionCalendar(cutoff.trim().ifEmpty { null }, weekends, dates!!)).errorOrNull() ?: "Guardado" }
            }) { Text("Guardar") }
        }
    }
}
