package org.stuvvion.stuvpayments.app.features.control

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.AuditEvent
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.dateTime
import org.stuvvion.stuvpayments.app.ui.rememberLoader

private const val PAGE = 50

@Composable
fun AuditScreen(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val first = rememberLoader(Unit) { api.audit(limit = PAGE) }
    var more by remember(first.data) { mutableStateOf(emptyList<AuditEvent>()) }
    var done by remember(first.data) { mutableStateOf((first.data?.size ?: 0) < PAGE) }
    var error by remember(first.data) { mutableStateOf<String?>(null) }
    val all = first.data.orEmpty() + more
    Screen("Bitácora", "Quién hizo cada cambio, cuándo y desde dónde. No se puede editar ni borrar") {
        Period(api, listOf("audit.csv" to "Bitácora")) { _, _ -> }
        StateBox(first.loading, first.error, all.isEmpty(), "Todavía no hay cambios", onRetry = { first.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                all.forEach { e -> GlassRow(auditLabel(e.action), "${dateTime(e.at)} · ${e.email ?: e.actor} · ${e.ip.ifEmpty { "sin IP" }}", trailing = { Text(outcome(e.status), color = if (e.status < 400) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error) }) }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!done) OutlinedButton(onClick = {
                scope.launch {
                    when (val r = api.audit(all.last().id, PAGE)) {
                        is ApiResult.Success -> { more = more + r.value; done = r.value.size < PAGE; error = null }
                        is ApiResult.Failure -> error = r.error.userMessage()
                    }
                }
            }) { Text("Ver más") }
        }
    }
}

private fun outcome(status: Int) = when { status < 400 -> "Hecho"; status == 403 -> "Sin permiso"; status < 500 -> "Rechazado"; else -> "Error" }

/** Una operación que no esté aquí se muestra tal como la registró el servidor. */
internal fun auditLabel(action: String): String {
    val (method, path) = action.split(' ', limit = 2).let { it[0] to it.getOrElse(1) { "" }.removePrefix("/api/v1/") }
    return when {
        path == "obligations" -> "Crear cobro"
        path == "obligations/{id}/cancel" -> "Anular cobro"
        path == "obligations/{id}/payments" -> "Registrar pago en caja"
        path == "obligations/{id}/signatures" -> "Tomar firma"
        path == "obligations/{id}/reminders" -> "Enviar recordatorio"
        path == "payments/{id}/refund" -> "Devolver pago"
        path == "incidents/{id}/resolve" -> "Resolver diferencia"
        path == "settlements" -> "Importar liquidación"
        path == "nuvei-account" -> "Cambiar cuenta de Nuvei"
        path == "reminder-rule" -> "Cambiar recordatorios automáticos"
        path == "collection-calendar" -> "Cambiar hora de corte"
        path == "access/schedules" -> if (method == "DELETE") "Quitar horario" else "Cambiar horario"
        path.startsWith("access/read-only/") -> "Cambiar permiso de solo consulta"
        path.startsWith("access/cashiers/") -> "Cambiar permiso de caja"
        path == "obligations/{id}/buyer" -> "Cambiar datos de la factura"
        path == "obligations/{id}/invoice/credit-note" -> "Anotar cómo se resolvió la nota de crédito"
        path == "obligations/{id}/invoice/credit-note/retry" -> "Emitir otra vez la nota de crédito"
        path == "invoicing-settings" -> "Cambiar facturación automática"
        path == "personal-data/preview" -> "Buscar datos personales"
        path == "personal-data/erasures" -> "Eliminar datos personales"
        path == "obligations/{id}/claims" -> "Registrar reclamo"
        path == "claims/{id}/answer" -> "Responder reclamo"
        path == "claim-settings" -> "Cambiar plazo de reclamos"
        path == "alerts/{id}/review" -> "Revisar alerta"
        path == "alert-settings" -> "Cambiar correo de alertas"
        path == "charge-settings" -> "Cambiar si se pide la identificación del cliente"
        path == "receipts/{id}/retry" -> "Reenviar confirmación de pago"
        path == "privacy-notice" -> "Cambiar aviso de privacidad"
        path == "webhook" -> if (method == "DELETE") "Quitar avisos de pago" else "Cambiar avisos de pago"
        path == "webhook/test" -> "Probar avisos de pago"
        path == "webhook/deliveries/{id}/retry" -> "Reenviar aviso de pago"
        path == "api-keys" -> "Crear clave de conexión"
        path == "api-keys/{id}" -> "Revocar clave de conexión"
        path == "ai/tokens/purchases" -> "Comprar tokens de IA"
        path.startsWith("ai/") -> "Usar la IA"
        path == "reports/daily" -> "Ver cierre diario"
        path.startsWith("reports/") -> "Descargar reporte"
        else -> action
    }
}
