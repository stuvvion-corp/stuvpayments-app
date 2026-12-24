package org.stuvvion.stuvpayments.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.stuvvion.stuvpayments.app.ui.AppIcons
import org.stuvvion.stuvpayments.app.ui.BrandLogo
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.GlassRow
import org.stuvvion.stuvpayments.app.ui.GlassTabBar
import org.stuvvion.stuvpayments.app.ui.TabItem

class NavItem(val key: String, val title: String, val icon: ImageVector)

private const val MORE = "more"
private val RAIL_FROM = 600.dp
private val SIDEBAR_FROM = 1000.dp
private val CONTENT_MAX = 1120.dp

/**
 * Navegación según el ancho de la ventana, igual en todas las plataformas:
 * - menos de 600 dp (teléfono): barra inferior con los destinos [primary] y «Más» para el resto;
 * - de 600 a 999 dp (iPad en vertical, teléfono en horizontal): riel lateral con iconos;
 * - desde 1000 dp (iPad en horizontal, Mac, Windows): barra lateral completa.
 *
 * [current] es la clave abierta, o null en la pantalla «Más». [onBack] existe mientras hay un detalle abierto.
 */
@Composable
fun AdaptiveShell(
    items: List<NavItem>, primary: Set<String>, current: String?, onSelect: (String?) -> Unit, onBack: (() -> Unit)?,
    username: String, onSignOut: () -> Unit, brand: @Composable (Modifier) -> Unit = { BrandLogo(it.height(22.dp)) }, content: @Composable () -> Unit,
) {
    // Cambiar de ancho (girar el iPad, redimensionar la ventana) mueve la pantalla abierta sin perder su estado.
    val latest by rememberUpdatedState(content)
    val screen = remember { movableContentOf { latest() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < RAIL_FROM
        val expanded = maxWidth >= SIDEBAR_FROM
        LaunchedEffect(compact, current) { if (!compact && current == null) onSelect(items.first().key) }
        if (compact) Column(Modifier.fillMaxSize()) {
            val secondary = current != null && current !in primary
            if (onBack != null) BackRow("Volver", onBack) else if (secondary) BackRow("Más") { onSelect(null) }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                if (current == null) MoreScreen(items.filter { it.key !in primary }, username, onSelect) else screen()
            }
            GlassTabBar(
                items.filter { it.key in primary }.map { TabItem(it.key, it.title, it.icon) } + TabItem(MORE, "Más", AppIcons.More),
                selected = if (current != null && current in primary) current else MORE,
                onSelect = { onSelect(if (it == MORE) null else it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            )
        } else Row(Modifier.fillMaxSize()) {
            Sidebar(items, current, onSelect, expanded, username, onSignOut, brand)
            VerticalDivider(color = MaterialTheme.colorScheme.outline)
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = CONTENT_MAX).fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
                    if (onBack != null) BackRow("Volver", onBack)
                    if (current != null) screen()
                }
            }
        }
    }
}

@Composable
private fun Sidebar(items: List<NavItem>, current: String?, onSelect: (String) -> Unit, expanded: Boolean, username: String, onSignOut: () -> Unit, brand: @Composable (Modifier) -> Unit) {
    Column(Modifier.width(if (expanded) 232.dp else 108.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface).padding(12.dp)) {
        if (expanded) brand(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 20.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item -> SidebarItem(item, item.key == current, expanded) { onSelect(item.key) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center) {
            if (expanded) Text(username, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = onSignOut) { Icon(AppIcons.SignOut, "Cerrar sesión", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun SidebarItem(item: NavItem, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.fillMaxWidth().clip(shape)
        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
        .selectable(selected, role = Role.Tab, onClick = onClick)
    val color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val weight = if (selected) FontWeight.SemiBold else FontWeight.Normal
    if (expanded) Row(base.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(item.icon, null, Modifier.size(18.dp), tint = color)
        Text(item.title, color = color, fontWeight = weight, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    } else Column(base.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(item.icon, null, Modifier.size(20.dp), tint = color)
        Text(item.title, color = color, fontWeight = weight, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BackRow(label: String, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.Back, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MoreScreen(items: List<NavItem>, username: String, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Más", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GlassCard(Modifier.fillMaxWidth()) {
            items.forEach { i -> GlassRow(i.title, trailing = { Icon(i.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }, onClick = { onPick(i.key) }) }
        }
    }
}
