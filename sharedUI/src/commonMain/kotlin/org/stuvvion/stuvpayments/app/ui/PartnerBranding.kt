package org.stuvvion.stuvpayments.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.features.payments.PartnerStatus
import org.stuvvion.stuvpayments.app.core.http.ApiResult

/** Color del socio en la aplicación. En modo oscuro se queda el normal: el color del socio es oscuro y no se leería. */
@Composable
fun PartnerColors(color: String?, content: @Composable () -> Unit) {
    val brand = color?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    val scheme = MaterialTheme.colorScheme
    val colors = if (brand == null || LocalGlassDark.current) scheme else {
        val soft = brand.copy(alpha = 0.12f).compositeOver(Color.White)
        scheme.copy(primary = brand, onPrimary = Color.White, primaryContainer = soft, onPrimaryContainer = brand, secondaryContainer = soft, onSecondaryContainer = brand)
    }
    MaterialTheme(colorScheme = colors, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography, content = content)
}

/** Nombre y logotipo del socio en lugar del de STUVVION. */
@Composable
fun PartnerMark(api: PaymentsApi, status: PartnerStatus, modifier: Modifier = Modifier) {
    val logo = rememberLoader(status.partnerLogo) {
        status.partnerLogo?.let { api.partnerLogo(it) } ?: ApiResult.Success(ByteArray(0))
    }.data?.takeIf { it.isNotEmpty() }?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        logo?.let { Image(it, null, Modifier.height(24.dp)) }
        Text(status.partnerName.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
