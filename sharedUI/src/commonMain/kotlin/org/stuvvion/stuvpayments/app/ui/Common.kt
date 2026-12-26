package org.stuvvion.stuvpayments.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage

// ---------- Carga de datos ----------

/** Recurso único con recarga. `key` cambia ⇒ recarga automática; `null` en `block` ⇒ sin consulta. */
@Stable
class Loader<T>(private val scope: CoroutineScope, private val block: suspend () -> ApiResult<T>?) {
    var data by mutableStateOf<T?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var job = 0

    fun reload() {
        val id = ++job
        scope.launch {
            loading = true; error = null
            when (val r = block()) {
                null -> { data = null }
                is ApiResult.Success -> if (id == job) data = r.value
                is ApiResult.Failure -> if (id == job) { data = null; error = r.error.userMessage() }
            }
            if (id == job) loading = false
        }
    }
}

@Composable
fun <T> rememberLoader(key: Any?, block: suspend () -> ApiResult<T>?): Loader<T> {
    val scope = rememberCoroutineScope()
    val loader = remember(key) { Loader(scope, block) }
    LaunchedEffect(loader) { loader.reload() }
    return loader
}

// ---------- Componentes ----------

@Composable
fun Screen(title: String, subtitle: String? = null, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        actions()
        content()
    }
}

@Composable
fun StateBox(loading: Boolean, error: String?, empty: Boolean = false, emptyText: String = "Sin resultados", onRetry: () -> Unit, content: @Composable () -> Unit) {
    when {
        loading -> CircularProgressIndicator()
        error != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(error, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRetry) { Text("Reintentar") }
        }
        empty -> Text(emptyText, style = MaterialTheme.typography.bodyMedium)
        else -> content()
    }
}

@Composable
fun Row2(content: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** Selector desplegable genérico. */
@Composable
fun <T> Picker(label: String, options: List<T>, selected: T?, text: (T) -> String, onSelect: (T?) -> Unit, allowClear: String? = null, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(selected?.let(text) ?: label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (allowClear != null) DropdownMenuItem(text = { Text(allowClear) }, onClick = { onSelect(null); open = false })
            options.forEach { o -> DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); open = false }) }
        }
    }
}

/** Confirmación explícita para operaciones sensibles. `action` devuelve el mensaje de error o null si tuvo éxito. */
@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String, onDismiss: () -> Unit, action: suspend () -> String?) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(message); error?.let { Text(it, color = MaterialTheme.colorScheme.error) } } },
        confirmButton = {
            Button(enabled = !busy, onClick = { busy = true; scope.launch { error = action(); busy = false; if (error == null) onDismiss() } }) { Text(if (busy) "Procesando…" else confirmLabel) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Diálogo con formulario; `submit` devuelve el mensaje de error o null. */
@Composable
fun FormDialog(title: String, submitLabel: String, canSubmit: Boolean, onDismiss: () -> Unit, submit: suspend () -> String?, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content(); error?.let { Text(it, color = MaterialTheme.colorScheme.error) } } },
        confirmButton = {
            Button(enabled = canSubmit && !busy, onClick = { busy = true; scope.launch { error = submit(); busy = false; if (error == null) onDismiss() } }) { Text(if (busy) "Guardando…" else submitLabel) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Convierte ApiResult en mensaje de error (null = éxito). */
fun ApiResult<*>.errorOrNull(): String? = (this as? ApiResult.Failure)?.error?.userMessage()

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- Formato ----------

/** Día de hoy en Ecuador, "AAAA-MM-DD". */
fun today(): String = (Clock.System.now() - 5.hours).toString().take(10)

fun day(iso: String?): String = iso?.take(10) ?: "—"
/** Fecha y hora de Ecuador continental (UTC−5, sin horario de verano). Un texto sin zona horaria se muestra tal cual. */
fun dateTime(iso: String?): String {
    if (iso == null) return "—"
    val local = Instant.parseOrNull(iso)?.let { (it - 5.hours).toString() } ?: iso
    return local.replace('T', ' ').take(16)
}

fun statusLabel(s: String): String = when (s) {
    "PENDING" -> "Pendiente"; "PAID" -> "Pagado"; "CANCELLED" -> "Anulado"; "REFUNDED" -> "Devuelto"; "APPROVED" -> "Aprobado"; "REVERSED" -> "Devuelto"
    "CARD" -> "Tarjeta"; "CASH" -> "Efectivo"; "TRANSFER" -> "Transferencia"; "OTHER" -> "Otro medio"
    "SENDING" -> "Enviando"; "SENT" -> "Enviado"; "FAILED" -> "No enviado"
    "AMOUNT_MISMATCH" -> "Importe distinto"; "EXCESS_PAYMENT" -> "Pago de más"; "PARTIAL_REFUND" -> "Devolución parcial"; "DISPUTE" -> "Disputa"
    "SETTLEMENT_MISMATCH" -> "Abono distinto"; "SETTLEMENT_OF_REVERSED" -> "Abono de un pago devuelto"
    "MATCHED" -> "Cuadra"; "UNKNOWN_PAYMENT" -> "Pago desconocido"; "ALREADY_SETTLED" -> "Ya conciliado"; "PAYMENT_REVERSED" -> "Pago devuelto"
    else -> s
}
