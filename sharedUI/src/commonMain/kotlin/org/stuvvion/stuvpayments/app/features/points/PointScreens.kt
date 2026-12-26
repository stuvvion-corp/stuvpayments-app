package org.stuvvion.stuvpayments.app.features.points

import org.stuvvion.stuvpayments.app.ui.wideDialog
import org.stuvvion.stuvpayments.app.ui.WideDialogProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.stuvvion.stuvpayments.app.features.payments.CollectionPoint
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.PointRequest
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.features.payments.parseCents
import org.stuvvion.stuvpayments.app.platform.Receipt
import org.stuvvion.stuvpayments.app.platform.qrPng
import org.stuvvion.stuvpayments.app.platform.rememberFileSaver
import org.stuvvion.stuvpayments.app.platform.rememberPrinter
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

/** QR grande para mostrar en pantalla, imprimir o guardar. */
@Composable
fun QrDialog(title: String, amount: String, rows: List<Pair<String, String>>, url: String, note: String, onClose: () -> Unit) {
    val png = remember(url) { qrPng(url) }
    val image = remember(png) { png.decodeToImageBitmap() }
    val printer = rememberPrinter()
    val save = rememberFileSaver()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (amount.isNotEmpty()) Text(amount, style = MaterialTheme.typography.headlineSmall)
                Image(image, "Código QR", Modifier.size(260.dp))
                Text(note, style = MaterialTheme.typography.bodySmall)
                Row2 {
                    OutlinedButton(onClick = { scope.launch { message = printer(Receipt(title, amount, rows, note, qr = png)) } }) { Text("Imprimir") }
                    OutlinedButton(onClick = { scope.launch { message = save("qr.png", png) } }) { Text("Guardar imagen") }
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(url)); message = "Enlace copiado" }) { Text("Copiar enlace") }
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
    )
}

private fun place(p: CollectionPoint) = listOf(p.branch, p.register).filter { it.isNotEmpty() }.joinToString(" · ")

/** Puntos de cobro con QR fijo. Solo el propietario los crea y cambia. */
@Composable
fun PointsScreen(api: PaymentsApi, isOwner: Boolean) {
    val points = rememberLoader(Unit) { api.points() }
    var showing by remember { mutableStateOf<CollectionPoint?>(null) }
    var editing by remember { mutableStateOf<CollectionPoint?>(null) }
    var creating by remember { mutableStateOf(false) }
    Screen("Cobro con QR", "Un QR fijo por local o caja. Quien lo escanea escribe sus datos y paga con tarjeta.", actions = {
        if (isOwner) Button(onClick = { creating = true }) { Text("Nuevo punto de cobro") }
    }) {
        StateBox(points.loading, points.error, points.data?.isEmpty() == true, "Todavía no hay puntos de cobro", onRetry = { points.reload() }) {
            GlassCard(Modifier.fillMaxWidth()) {
                points.data.orEmpty().forEach { p ->
                    val value = p.amountCents?.let(::formatCents) ?: "Valor libre"
                    GlassRow("${p.name} · $value", listOf(p.code, place(p), if (p.active) "" else "Desactivado").filter { it.isNotEmpty() }.joinToString(" · "), trailing = {
                        Row2 {
                            if (p.active) TextButton(onClick = { showing = p }) { Text("Ver QR") }
                            if (isOwner) TextButton(onClick = { editing = p }) { Text("Editar") }
                        }
                    })
                }
            }
        }
        Text("Este QR abre la página de pago de tu organización. No es un QR bancario: no se lee desde la opción de QR de la aplicación de un banco.", style = MaterialTheme.typography.bodySmall)
    }
    showing?.let { p ->
        QrDialog(p.name, p.amountCents?.let(::formatCents).orEmpty(), listOfNotNull(place(p).ifEmpty { null }?.let { "Lugar" to it }, "Concepto" to p.concept), p.url,
            "Escanea con la cámara de tu teléfono para pagar.", { showing = null })
    }
    if (creating) PointDialog(api, null) { creating = false; points.reload() }
    editing?.let { PointDialog(api, it) { editing = null; points.reload() } }
}

@Composable
private fun PointDialog(api: PaymentsApi, old: CollectionPoint?, onClose: () -> Unit) {
    var code by remember { mutableStateOf(old?.code.orEmpty()) }
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var branch by remember { mutableStateOf(old?.branch.orEmpty()) }
    var register by remember { mutableStateOf(old?.register.orEmpty()) }
    var concept by remember { mutableStateOf(old?.concept.orEmpty()) }
    var amount by remember { mutableStateOf(old?.amountCents?.let { "${it / 100}.${(it % 100).toString().padStart(2, '0')}" }.orEmpty()) }
    var vat by remember { mutableStateOf(old?.vatPercent?.toString()?.removeSuffix(".0") ?: "15") }
    var active by remember { mutableStateOf(old?.active ?: true) }
    val cents = parseCents(amount)
    val percent = vat.replace(',', '.').toDoubleOrNull()
    val ready = code.isNotBlank() && name.isNotBlank() && concept.isNotBlank() && (amount.isBlank() || cents != null) && percent != null
    FormDialog(if (old == null) "Nuevo punto de cobro" else "Editar punto de cobro", "Guardar", ready, onClose, submit = {
        val body = PointRequest(code.trim(), name.trim(), branch.trim(), register.trim(), concept.trim(), cents, percent!!, active)
        (if (old == null) api.createPoint(body) else api.updatePoint(old.id, body)).errorOrNull()
    }) {
        if (old == null) Field("Código corto (ej. CAJA1)", code, { code = it })
        Field("Nombre", name, { name = it })
        Field("Sucursal (opcional)", branch, { branch = it })
        Field("Caja (opcional)", register, { register = it })
        Field("Concepto", concept, { concept = it })
        Field("Valor fijo en US$ (vacío: lo escribe quien paga)", amount, { amount = it })
        Field("IVA incluido (%)", vat, { vat = it })
        if (old != null) Row2 { Text("Activo"); Switch(active, { active = it }) }
    }
}
