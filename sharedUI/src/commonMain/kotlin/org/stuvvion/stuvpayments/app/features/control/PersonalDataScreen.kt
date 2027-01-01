package org.stuvvion.stuvpayments.app.features.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.ErasureSummary
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

@Composable
fun PersonalDataScreen(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    var identifier by remember { mutableStateOf("") }
    var found by remember(identifier) { mutableStateOf<ErasureSummary?>(null) }
    var message by remember(identifier) { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    Screen("Datos personales", "Cuando una persona pide que elimines sus datos. La ley te da 15 días para responderle") {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Correo o número de identificación", identifier, { identifier = it }, hint = "Comprueba antes que quien lo pide es esa persona")
            Button(enabled = identifier.trim().length >= 3, onClick = {
                scope.launch { when (val r = api.previewErasure(identifier.trim())) { is ApiResult.Success -> { found = r.value; message = null }; is ApiResult.Failure -> message = r.error.userMessage() } }
            }) { Text("Buscar") }
            message?.let { Text(it) }
            found?.let { s ->
                val lines = erasureLines(s)
                if (lines.isEmpty()) Text("No hay datos guardados con ese dato.") else {
                    lines.forEach { Text(it) }
                    if (s.erased + s.retained + s.otherErased > 0) Button(onClick = { confirming = true }) { Text("Eliminar datos") }
                }
                Text("No borra lo que ya tienen la pasarela de pago, Facturación, los correos enviados ni las copias de seguridad.", style = MaterialTheme.typography.bodySmall)
            }
        }
        PrivacyNoticeSection(api)
    }
    if (confirming) ConfirmDialog("Eliminar los datos de $identifier", erasureLines(found!!).joinToString("\n\n") + "\n\nNo se puede deshacer.", "Eliminar", { confirming = false }) {
        api.eraseData(identifier.trim()).also { if (it is ApiResult.Success) { found = null; message = "Datos eliminados" } }.errorOrNull()
    }
}

/** Dirección del aviso de privacidad que enlazan las páginas de pago y de reclamos. */
@Composable
private fun PrivacyNoticeSection(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val saved = rememberLoader(Unit) { api.privacyNotice() }
    var url by remember(saved.data) { mutableStateOf(saved.data?.url.orEmpty()) }
    var message by remember { mutableStateOf<String?>(null) }
    SectionTitle("Aviso de privacidad")
    StateBox(saved.loading, saved.error, false, "", onRetry = { saved.reload() }) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Dirección de tu aviso", url, { url = it; message = null }, hint = "Por ejemplo, https://tuempresa.com/privacidad. La verán quienes te pagan o presentan un reclamo")
            Button(onClick = { scope.launch { message = api.savePrivacyNotice(url.trim()).errorOrNull() ?: if (url.isBlank()) "Aviso quitado" else "Aviso guardado" } }) { Text("Guardar") }
            message?.let { Text(it) }
        }
    }
}

internal fun erasureLines(s: ErasureSummary): List<String> = buildList {
    fun count(n: Int) = if (n == 1) "1 cobro" else "$n cobros"
    if (s.erased > 0) add("${count(s.erased)} sin pagos: se eliminan nombre, correo, identificación, referencia, concepto y firma.")
    if (s.retained > 0) add("${count(s.retained)} con pagos: se elimina el correo. Lo demás se conserva por obligación tributaria hasta el ${s.retainedUntil}, como máximo, y luego se elimina solo.")
    if (s.pending > 0) add("${count(s.pending)} por cobrar o con un reclamo sin responder: no se tocan. Resuélvelos primero.")
    if (s.otherErased > 0) add("Beneficiarios u órdenes de pago que se eliminan: ${s.otherErased}.")
    if (s.otherRetained > 0) add("Beneficiarios u órdenes de pago que se conservan por ahora (remesa en curso o pago que hay que respaldar): ${s.otherRetained}.")
}
