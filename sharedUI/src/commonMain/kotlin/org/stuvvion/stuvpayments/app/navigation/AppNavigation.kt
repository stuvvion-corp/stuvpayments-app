package org.stuvvion.stuvpayments.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import org.stuvvion.stuvpayments.app.core.auth.SessionUser
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.stuvvion.stuvpayments.app.features.assistant.AssistantScreen
import org.stuvvion.stuvpayments.app.features.payments.HomeScreen
import org.stuvvion.stuvpayments.app.features.payments.IncidentsScreen
import org.stuvvion.stuvpayments.app.features.payments.NewObligationScreen
import org.stuvvion.stuvpayments.app.features.payments.ObligationDetailScreen
import org.stuvvion.stuvpayments.app.features.payments.ObligationsScreen
import org.stuvvion.stuvpayments.app.features.payments.SettlementScreen
import org.stuvvion.stuvpayments.app.features.settings.AccessScreen
import org.stuvvion.stuvpayments.app.features.settings.NuveiScreen
import org.stuvvion.stuvpayments.app.features.settings.OutsideScheduleScreen
import org.stuvvion.stuvpayments.app.features.settings.ReminderRuleScreen
import org.stuvvion.stuvpayments.app.features.settings.SettingsScreen
import org.stuvvion.stuvpayments.app.ui.AppIcons
import org.stuvvion.stuvpayments.app.ui.rememberLoader

enum class Route(val title: String, val icon: ImageVector, val ownerOnly: Boolean = false) {
    Home("Inicio", AppIcons.Home), New("Nuevo cobro", AppIcons.New), Obligations("Cobros", AppIcons.List), Assistant("Asistente", AppIcons.Assistant), Incidents("Diferencias", AppIcons.Alert),
    Settlement("Conciliación", AppIcons.Upload, true), Reminders("Recordatorios", AppIcons.Mail, true), Access("Horarios", AppIcons.Clock, true), Nuvei("Nuvei", AppIcons.Card, true), Settings("Ajustes", AppIcons.Settings),
}

private val PRIMARY = setOf(Route.Home.name, Route.New.name, Route.Obligations.name)

/** Los operadores cobran, piden firmas e imprimen; la administración se muestra solo a OWNER, y el backend la vuelve a autorizar. */
@Composable
fun AppNavigation(user: SessionUser, container: AppContainer, appearance: String, onAppearance: (String) -> Unit, onSignOut: () -> Unit) {
    val api = container.payments
    val isOwner = user.organizationRole == "OWNER"
    val access = rememberLoader(user.userId) { if (isOwner) null else api.myAccess() }
    if (access.data?.allowedNow == false) return OutsideScheduleScreen(access.data?.schedule, access::reload, onSignOut)
    var route by remember { mutableStateOf<Route?>(Route.Home) } // null = pantalla "Más"
    var obligation by remember { mutableStateOf<String?>(null) }
    val open = { id: String -> obligation = id }
    val id = obligation

    AdaptiveShell(
        items = Route.entries.filter { !it.ownerOnly || isOwner }.map { NavItem(it.name, it.title, it.icon) },
        primary = PRIMARY, current = route?.name, onSelect = { obligation = null; route = it?.let(Route::valueOf) },
        onBack = if (id != null) ({ obligation = null }) else null, username = user.username, onSignOut = onSignOut,
    ) {
        if (id != null) ObligationDetailScreen(api, id, isOwner)
        else when (route) {
            null -> Unit
            Route.Home -> HomeScreen(api, user, onNew = { route = Route.New }, onOpen = open)
            Route.New -> NewObligationScreen(api, onCreated = { route = Route.Obligations; obligation = it })
            Route.Obligations -> ObligationsScreen(api, onNew = { route = Route.New }, onOpen = open)
            Route.Assistant -> AssistantScreen(api, isOwner, open)
            Route.Incidents -> IncidentsScreen(api, isOwner, open)
            Route.Settlement -> SettlementScreen(api)
            Route.Reminders -> ReminderRuleScreen(api)
            Route.Access -> AccessScreen(api)
            Route.Nuvei -> NuveiScreen(api)
            Route.Settings -> SettingsScreen(user, container.lock, appearance, onAppearance, onSignOut)
        }
    }
}
