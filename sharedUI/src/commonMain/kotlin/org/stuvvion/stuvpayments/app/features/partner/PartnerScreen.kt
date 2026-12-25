package org.stuvvion.stuvpayments.app.features.partner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.formatCents
import org.stuvvion.stuvpayments.app.ui.ConfirmDialog
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.FormDialog
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.Row2
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import org.stuvvion.stuvpayments.app.features.payments.BrandRequest
import org.stuvvion.stuvpayments.app.features.payments.Merchant
import org.stuvvion.stuvpayments.app.features.payments.PartnerStatus
import org.stuvvion.stuvpayments.app.platform.rememberFilePicker

/** Socios y marca blanca. Un socio ve su marca y sus comercios; un comercio se une con el código que le dio su socio. */
@Composable
fun PartnerScreen(api: PaymentsApi, onChanged: () -> Unit = {}) {
    val status = rememberLoader(Unit) { api.partner() }
    Screen("Socio", "Marca blanca: las páginas de pago de los comercios llevan la marca de su socio") {
        StateBox(status.loading, status.error, onRetry = { status.reload() }) {
            val s = status.data ?: return@StateBox
            Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.isPartner) PartnerSide(api, s) { status.reload() } else MerchantSide(api, s) { status.reload(); onChanged() }
            }
        }
    }
}

@Composable
private fun MerchantSide(api: PaymentsApi, s: PartnerStatus, reload: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (s.linkedAt != null) {
        Text("Tu socio es ${s.partnerName ?: "una organización que todavía no puso su marca"}. Ve cuánto cobras y cuánto tienes pendiente, no tus cobros ni los datos de tus clientes.")
        s.commissionBps?.takeIf { it > 0 }?.let { Text("Comisión que anotó tu socio: ${percent(it)} % de lo cobrado. Aquí no se cobra ni se descuenta.") }
        OutlinedButton(onClick = { leaving = true }) { Text("Dejar a este socio") }
    } else {
        Text("Si un socio te dio un código, escríbelo aquí. Podrá ver tus totales cobrados y pendientes, y tus páginas de pago llevarán su marca.")
        Field("Código del socio", code, { code = it })
        Button(enabled = code.isNotBlank(), onClick = { scope.launch { message = api.joinPartner(code.trim()).errorOrNull(); if (message == null) reload() } }) { Text("Unirme") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (leaving) ConfirmDialog("Dejar a tu socio", "Tus páginas de pago volverán a la apariencia normal.", "Dejar", { leaving = false; reload() }) { api.leavePartner().errorOrNull() }
}

@Composable
private fun PartnerSide(api: PaymentsApi, s: PartnerStatus, reload: () -> Unit) {
    var month by remember { mutableStateOf<String?>(null) } // null = últimos 30 días
    var typedMonth by remember { mutableStateOf("") }
    var rating by remember { mutableStateOf<Merchant?>(null) }
    val merchants = rememberLoader(month) { api.merchants(month) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var name by remember(s) { mutableStateOf(s.brand?.name.orEmpty()) }
    var color by remember(s) { mutableStateOf(s.brand?.color ?: "#A34E2F") }
    var support by remember(s) { mutableStateOf(s.brand?.support.orEmpty()) }
    var label by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Merchant?>(null) }
    val pick = rememberFilePicker(listOf("png")) { file -> scope.launch { message = api.saveLogo(file.bytes).errorOrNull() ?: "Logotipo guardado"; reload() } }
    message?.let { Text(it) }
    SectionTitle("Tu marca")
    Field("Nombre", name, { name = it })
    Field("Color (#RRGGBB)", color, { color = it }, hint = "Oscuro, para que se lea el texto blanco del botón")
    Field("Contacto de soporte (opcional)", support, { support = it })
    Button(enabled = name.isNotBlank(), onClick = { scope.launch { message = api.saveBrand(BrandRequest(name.trim(), color.trim(), support.trim())).errorOrNull() ?: "Marca guardada"; reload() } }) { Text("Guardar marca") }
    val brand = s.brand
    if (brand != null) Row2 {
        OutlinedButton(onClick = pick) { Text(if (brand.hasLogo) "Cambiar logotipo" else "Subir logotipo (PNG, hasta 100 KB)") }
        if (brand.hasLogo) TextButton(onClick = { scope.launch { message = api.removeLogo().errorOrNull(); reload() } }) { Text("Quitar logotipo") }
    }
    SectionTitle("Invitar un comercio")
    Field("Nombre del comercio", label, { label = it })
    Button(enabled = label.isNotBlank(), onClick = {
        scope.launch {
            when (val r = api.invite(label.trim())) {
                is ApiResult.Success -> { clipboard.setText(AnnotatedString(r.value.code)); message = "Código ${r.value.code} copiado. Sirve una sola vez y vence en 7 días"; label = "" }
                is ApiResult.Failure -> message = r.error.userMessage()
            }
        }
    }) { Text("Crear código") }
    SectionTitle("Comercios")
    Row2 {
        Field("Mes (AAAA-MM)", typedMonth, { typedMonth = it }, Modifier.width(240.dp), hint = "Vacío: últimos 30 días")
        TextButton(onClick = { month = typedMonth.trim().ifEmpty { null }; merchants.reload() }) { Text("Ver") }
    }
    StateBox(merchants.loading, merchants.error, merchants.data?.isEmpty() == true, "Todavía no hay comercios", onRetry = { merchants.reload() }) {
        GlassCard(Modifier.fillMaxWidth()) {
            merchants.data.orEmpty().forEach { m ->
                GlassRow(m.label, "Cobrado ${month?.let { "en $it" } ?: "en 30 días"}: ${formatCents(m.paidCents)} (${m.paidCount}) · Pendiente: ${formatCents(m.pendingCents)} (${m.pendingCount})" +
                    (if (m.commissionBps > 0) " · Comisión ${percent(m.commissionBps)} %: ${formatCents(m.commissionCents)}" else ""), trailing = {
                    Row2 { TextButton(onClick = { rating = m }) { Text("Comisión") }; TextButton(onClick = { removing = m }) { Text("Quitar") } }
                })
            }
        }
    }
    rating?.let { m ->
        var rate by remember(m.id) { mutableStateOf(percent(m.commissionBps)) }
        val bps = parseBps(rate)
        FormDialog("Comisión de ${m.label}", "Guardar", bps != null, { rating = null; merchants.reload() }, submit = { api.saveCommission(m.id, bps ?: 0).errorOrNull() }) {
            Text("Porcentaje que acordaste con el comercio. Él lo ve. Solo se calcula: aquí no se cobra ni se descuenta.")
            Field("Porcentaje (0 a 50)", rate, { rate = it })
        }
    }
    removing?.let { m -> ConfirmDialog("Quitar a ${m.label}", "Dejará de usar tu marca.", "Quitar", { removing = null; merchants.reload() }) { api.removeMerchant(m.id).errorOrNull() } }
}

/** 150 → "1,50". */
private fun percent(bps: Int) = "${bps / 100},${(bps % 100).toString().padStart(2, '0')}"

/** "1,5" → 150. null si no es un porcentaje de 0 a 50 con hasta dos decimales. */
private fun parseBps(text: String): Int? {
    val parts = Regex("^(\\d{1,2})(?:[.,](\\d{1,2}))?$").find(text.trim())?.groupValues ?: return null
    return (parts[1].toInt() * 100 + parts[2].padEnd(2, '0').toInt()).takeIf { it <= 5000 }
}
