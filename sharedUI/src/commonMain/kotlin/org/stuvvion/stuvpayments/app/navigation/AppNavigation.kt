package org.stuvvion.stuvpayments.app.navigation

import org.stuvvion.stuvpayments.app.ui.TeamHeader
import org.stuvvion.stuvpayments.app.ui.PartnerMark
import org.stuvvion.stuvpayments.app.ui.PartnerColors
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import org.stuvvion.stuvpayments.app.core.auth.SessionUser
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.stuvvion.stuvpayments.app.features.assistant.AssistantScreen
import org.stuvvion.stuvpayments.app.features.claims.ClaimsScreen
import org.stuvvion.stuvpayments.app.features.control.AlertsScreen
import org.stuvvion.stuvpayments.app.features.control.ApiKeysScreen
import org.stuvvion.stuvpayments.app.features.control.AuditScreen
import org.stuvvion.stuvpayments.app.features.control.PersonalDataScreen
import org.stuvvion.stuvpayments.app.features.control.ReportsScreen
import org.stuvvion.stuvpayments.app.features.disbursements.DisbursementsScreen
import org.stuvvion.stuvpayments.app.features.invoicing.InvoicesScreen
import org.stuvvion.stuvpayments.app.features.partner.PartnerScreen
import org.stuvvion.stuvpayments.app.features.payments.HomeScreen
import org.stuvvion.stuvpayments.app.features.payments.IncidentsScreen
import org.stuvvion.stuvpayments.app.features.payments.NewObligationScreen
import org.stuvvion.stuvpayments.app.features.payments.ObligationDetailScreen
import org.stuvvion.stuvpayments.app.features.payments.ObligationsScreen
import org.stuvvion.stuvpayments.app.features.payments.SettlementScreen
import org.stuvvion.stuvpayments.app.features.points.PointsScreen
import org.stuvvion.stuvpayments.app.features.remittance.RemittanceScreen
import org.stuvvion.stuvpayments.app.features.settings.AccessScreen
import org.stuvvion.stuvpayments.app.features.settings.IntegrationsScreen
import org.stuvvion.stuvpayments.app.features.settings.OutsideScheduleScreen
import org.stuvvion.stuvpayments.app.features.settings.ReminderRuleScreen
import org.stuvvion.stuvpayments.app.features.settings.SettingsScreen
import org.stuvvion.stuvpayments.app.ui.AppIcons
import org.stuvvion.stuvpayments.app.ui.rememberLoader

enum class Route(val title: String, val icon: ImageVector, val ownerOnly: Boolean = false) {
    Home("Inicio", AppIcons.Home), New("Nuevo cobro", AppIcons.New), Obligations("Cobros", AppIcons.List), Points("Cobro con QR", AppIcons.Qr), Remittance("Remesas", AppIcons.Upload, true), Disbursements("Órdenes de pago", AppIcons.Upload), Partner("Socio", AppIcons.Person, true), Assistant("Asistente", AppIcons.Assistant), Incidents("Diferencias", AppIcons.Alert), Claims("Reclamos", AppIcons.Claim),
    Invoices("Facturas", AppIcons.Invoice), Reports("Cierre y reportes", AppIcons.Chart),
    Settlement("Conciliación", AppIcons.Upload, true), Reminders("Recordatorios", AppIcons.Mail, true), Access("Accesos", AppIcons.Clock, true), Audit("Bitácora", AppIcons.Shield, true), Alerts("Alertas", AppIcons.Bell, true),
    Integrations("Integraciones", AppIcons.Card, true), Keys("Conexiones", AppIcons.Link, true), Personal("Datos personales", AppIcons.Person, true), Settings("Ajustes", AppIcons.Settings),
}

/** Lo que ve quien solo consulta. */
private val READ_ONLY = setOf(Route.Home, Route.Obligations, Route.Points, Route.Incidents, Route.Claims, Route.Invoices, Route.Reports, Route.Audit, Route.Alerts, Route.Settings)
private val PRIMARY = setOf(Route.Home.name, Route.New.name, Route.Obligations.name)

/** Los operadores cobran, piden firmas e imprimen; la administración se muestra solo a OWNER, y el backend la vuelve a autorizar. */
@Composable
fun AppNavigation(user: SessionUser, container: AppContainer, appearance: String, onAppearance: (String) -> Unit, onSignOut: () -> Unit) {
    val api = container.payments
    val isOwner = user.organizationRole == "OWNER"
    val access = rememberLoader(user.userId) { if (isOwner) null else api.myAccess() }
    if (access.data?.allowedNow == false) return OutsideScheduleScreen(access.data?.schedule, access::reload, onSignOut)
    val readOnly = access.data?.readOnly == true
    // Solo aparece si el servidor tiene un operador de remesas conectado.
    val remittance = rememberLoader(user.userId) { if (isOwner) api.remittanceStatus() else null }.data
    val canWrite = !readOnly
    val partner = rememberLoader(user.userId) { api.partner() }
    val branded = partner.data?.takeIf { it.partnerName != null }
    var route by remember { mutableStateOf<Route?>(Route.Home) } // null = pantalla "Más"
    var obligation by remember { mutableStateOf<String?>(null) }
    val open = { id: String -> obligation = id }
    val id = obligation

    val team = rememberLoader(user.userId) { api.team() }.data?.organizationName
    PartnerColors(branded?.partnerColor) {
    AdaptiveShell(
        items = Route.entries.filter { (it != Route.Remittance || remittance?.enabled == true) && if (readOnly) it in READ_ONLY else !it.ownerOnly || isOwner }.map { NavItem(it.name, it.title, it.icon) },
        primary = PRIMARY, current = route?.name, onSelect = { obligation = null; route = it?.let(Route::valueOf) },
        onBack = if (id != null) ({ obligation = null }) else null, username = user.username, onSignOut = onSignOut,
        brand = { if (branded != null) PartnerMark(api, branded, it) else TeamHeader(team ?: "STUVVION", it) },
    ) {
        if (id != null) ObligationDetailScreen(api, id, isOwner, canWrite, canCollect = isOwner || canWrite && access.data?.canRecordPayments == true)
        else when (route) {
            null -> Unit
            Route.Home -> HomeScreen(api, user, canWrite, onNew = { route = Route.New }, onOpen = open)
            Route.New -> NewObligationScreen(api, onCreated = { route = Route.Obligations; obligation = it })
            Route.Obligations -> ObligationsScreen(api, canWrite, onNew = { route = Route.New }, onOpen = open)
            Route.Points -> PointsScreen(api, isOwner)
            Route.Remittance -> RemittanceScreen(api, remittance?.simulated == true)
            Route.Disbursements -> DisbursementsScreen(api, isOwner)
            Route.Partner -> PartnerScreen(api, onChanged = partner::reload)
            Route.Assistant -> AssistantScreen(api, open)
            Route.Incidents -> IncidentsScreen(api, isOwner, canWrite, open)
            Route.Claims -> ClaimsScreen(api, isOwner, canWrite, open)
            Route.Invoices -> InvoicesScreen(api, isOwner, open)
            Route.Personal -> PersonalDataScreen(api)
            Route.Reports -> ReportsScreen(api, isOwner)
            Route.Audit -> AuditScreen(api)
            Route.Alerts -> AlertsScreen(api, isOwner)
            Route.Keys -> ApiKeysScreen(api)
            Route.Settlement -> SettlementScreen(api)
            Route.Reminders -> ReminderRuleScreen(api)
            Route.Access -> AccessScreen(api)
            Route.Integrations -> IntegrationsScreen(api)
            Route.Settings -> SettingsScreen(user, container.lock, appearance, onAppearance, onSignOut)
        }
    }
    }
}
