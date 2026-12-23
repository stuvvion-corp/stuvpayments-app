package org.stuvvion.stuvpayments.app.features.payments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.stuvvion.stuvpayments.app.core.auth.SessionUser
import org.stuvvion.stuvpayments.app.ui.CardColumns
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.rememberLoader

@Composable
fun HomeScreen(api: PaymentsApi, user: SessionUser, canWrite: Boolean, onNew: () -> Unit, onOpen: (String) -> Unit) {
    val summary = rememberLoader(Unit) { api.summary() }
    val recent = rememberLoader(Unit) { api.obligations(null, limit = 5) }
    Screen("Inicio", user.username, actions = { if (canWrite) Button(onClick = onNew) { Text("Nuevo cobro") } }) {
        StateBox(summary.loading, summary.error, onRetry = { summary.reload(); recent.reload() }) {
            summary.data?.let { s ->
                CardColumns {
                    Figure("Por cobrar", formatCents(s.pendingCents), count(s.pendingCount, "cobro pendiente", "cobros pendientes"))
                    Figure("Vencido", formatCents(s.overdueCents), count(s.overdueCount, "cobro vencido", "cobros vencidos"))
                    Figure("Pagado, sin abonar en el banco", formatCents(s.unsettledCents), count(s.unsettledCount, "pago", "pagos"))
                    Figure("Diferencias por revisar", s.openIncidents.toString(), if (s.openIncidents == 0L) "Todo cuadra" else "Revísalas en Diferencias")
                }
            }
        }
        SectionTitle("Últimos cobros")
        StateBox(recent.loading, recent.error, recent.data?.isEmpty() == true, "Aún no hay cobros", onRetry = { recent.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) { recent.data.orEmpty().forEach { ObligationRow(it) { onOpen(it.id) } } }
        }
    }
}

private fun count(n: Long, one: String, many: String) = "$n ${if (n == 1L) one else many}"

@Composable
private fun Figure(label: String, value: String, detail: String) = GlassCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
