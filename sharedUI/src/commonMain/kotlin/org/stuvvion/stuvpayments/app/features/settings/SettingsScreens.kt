package org.stuvvion.stuvpayments.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.stuvvion.stuvpayments.app.core.auth.SessionUser
import org.stuvvion.stuvpayments.app.core.http.ApiResult
import org.stuvvion.stuvpayments.app.core.http.userMessage
import org.stuvvion.stuvpayments.app.core.lock.AppLock
import org.stuvvion.stuvpayments.app.features.payments.AccessSchedule
import org.stuvvion.stuvpayments.app.features.payments.AccessWindow
import org.stuvvion.stuvpayments.app.features.payments.Member
import org.stuvvion.stuvpayments.app.features.payments.Integration
import org.stuvvion.stuvpayments.app.features.payments.IntegrationRequest
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi
import org.stuvvion.stuvpayments.app.ui.Field
import org.stuvvion.stuvpayments.app.ui.GlassCard
import org.stuvvion.stuvpayments.app.ui.InfoRow
import org.stuvvion.stuvpayments.app.ui.Picker
import org.stuvvion.stuvpayments.app.ui.Screen
import org.stuvvion.stuvpayments.app.ui.SectionTitle
import org.stuvvion.stuvpayments.app.ui.StateBox
import org.stuvvion.stuvpayments.app.ui.errorOrNull
import org.stuvvion.stuvpayments.app.ui.rememberLoader

@Composable
fun SettingsScreen(user: SessionUser, lock: AppLock, appearance: String, onAppearance: (String) -> Unit, onSignOut: () -> Unit) {
    Screen("Ajustes") {
        SectionTitle("Tu cuenta")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoRow("Usuario", user.username)
                InfoRow("Rol", if (user.organizationRole == "OWNER") "Administrador" else "Operador")
            }
        }
        BiometricSetting(lock, user.userId)
        SectionTitle("Apariencia")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { (v, label) -> FilterChip(appearance == v, { onAppearance(v) }, { Text(label) }) }
        }
        OutlinedButton(onClick = onSignOut) { Text("Cerrar sesión", color = MaterialTheme.colorScheme.error) }
    }
}

/** Es voluntario: se explica qué ocurre con la huella antes de activarlo, y la contraseña sigue sirviendo. */
@Composable
private fun BiometricSetting(lock: AppLock, userId: String) {
    val scope = rememberCoroutineScope()
    val enabledFor by lock.enabledFor.collectAsState()
    var available by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { available = lock.biometrics.available() }
    val enabled = enabledFor == userId
    SectionTitle("Entrar con huella")
    when {
        available == null -> Text("Comprobando el lector…")
        available == false && !enabled -> Text("Este equipo no tiene un lector configurado. Actívalo primero en los ajustes del sistema.", style = MaterialTheme.typography.bodyMedium)
        else -> {
            Text(
                "Es opcional. Tu huella la comprueba ${lock.biometrics.name} en este equipo: STUVVION no la recibe ni la guarda. Siempre podrás entrar con tu contraseña. " +
                    "La app se bloquea al abrirla y tras 10 minutos sin uso.",
                style = MaterialTheme.typography.bodyMedium,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (enabled) {
                    OutlinedButton(onClick = lock::lock) { Text("Bloquear ahora") }
                    OutlinedButton(onClick = lock::disable) { Text("Desactivar") }
                } else Button(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch { if (!lock.enable(userId)) error = "No se pudo comprobar tu huella"; busy = false }
                }) { Text(if (busy) "Esperando…" else "Acepto y activar") }
            }
        }
    }
}

/** Pasarelas de pago que el comercio conecta con sus propias credenciales. Las claves viajan por HTTPS, se guardan cifradas y no se vuelven a mostrar. */
@Composable
fun IntegrationsScreen(api: PaymentsApi) {
    val list = rememberLoader(Unit) { api.integrations() }
    var open by remember { mutableStateOf<String?>(null) }
    Screen("Integraciones", "Conecta tu pasarela de pago. Cobra una a la vez y el dinero llega directamente a tu cuenta.") {
        // Al guardar se recarga la lista: el formulario abierto sigue en pantalla mientras tanto.
        StateBox(list.loading && list.data == null, list.error, onRetry = { list.reload() }) {
            Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.data.orEmpty().forEach { item ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionTitle(item.name)
                            Text(item.description, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                when { item.enabled -> "Activa: con ella se cobra"; item.configured -> "Configurada, apagada"; else -> "Sin configurar" },
                                color = if (item.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { open = if (open == item.provider) null else item.provider }) { Text(if (open == item.provider) "Cerrar" else "Configurar ${item.name}") }
                            if (open == item.provider) IntegrationForm(api, item, onSaved = list::reload)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntegrationForm(api: PaymentsApi, item: Integration, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(item.displayName) }
    var live by remember { mutableStateOf(item.environment == "LIVE") }
    val values = remember { mutableStateMapOf<String, String>().apply { item.fields.forEach { put(it.name, it.value) } } }
    var enabled by remember { mutableStateOf(!item.configured || item.enabled) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Field("Nombre que verá quien paga", name, { name = it })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!live, { live = false }, { Text("Pruebas") }); FilterChip(live, { live = true }, { Text("Producción: cobra dinero real") })
    }
    Text("Dirección de avisos: regístrala en ${item.name}. Sin ella, los pagos no se confirman.", style = MaterialTheme.typography.bodyMedium)
    SelectionContainer { Text(item.callbackUrl) }
    item.fields.forEach { f ->
        val keep = if (f.hidden && item.configured) "Déjalo vacío para conservar el actual" else f.hint.ifEmpty { null }
        Field(f.label, values[f.name].orEmpty(), { values[f.name] = it }, secret = f.hidden, hint = keep)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Switch(enabled, { enabled = it }); Text("Cobrar con ${item.name}") }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    val complete = item.fields.all { values[it.name].orEmpty().isNotBlank() || it.hidden && item.configured }
    Button(enabled = !busy && name.trim().length >= 2 && complete, onClick = {
        busy = true
        scope.launch {
            val typed = values.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
            error = api.saveIntegration(item.provider, IntegrationRequest(name.trim(), if (live) "LIVE" else "TEST", typed, enabled)).errorOrNull()
            busy = false
            if (error == null) onSaved()
        }
    }) { Text(if (busy) "Guardando…" else "Guardar") }
}

private val DAYS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

/** Un tramo por día. Si la API guarda varios tramos en un día (otro cliente los creó), aquí se ve el primero y al guardar queda uno. */
@Composable
fun AccessScreen(api: PaymentsApi) {
    val scope = rememberCoroutineScope()
    val schedules = rememberLoader(Unit) { api.schedules() }
    val members = rememberLoader(Unit) { api.members() }
    val readOnly = rememberLoader(Unit) { api.readOnlyMembers() }
    val cashiers = rememberLoader(Unit) { api.cashiers() }
    var member by remember { mutableStateOf<Member?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val current = schedules.data?.firstOrNull { it.userId == member?.id }
    val hours = remember { mutableStateMapOf<Int, Pair<String, String>>() }
    LaunchedEffect(schedules.data, member) {
        hours.clear()
        current?.windows?.forEach { w -> if (w.day !in hours) hours[w.day] = w.from.take(5) to w.to.take(5) }
        if (current == null) (1..5).forEach { hours[it] = "08:00" to "18:00" }
    }
    val valid = hours.values.all { (a, b) -> TIME.matches(a) && TIME.matches(b) && a < b }
    fun run(action: suspend () -> ApiResult<*>, ok: String) = scope.launch { message = action().let { if (it is ApiResult.Failure) it.error.userMessage() else ok.also { schedules.reload() } } }

    Screen("Accesos", "Fuera de su horario, los operadores no pueden usar el sistema. A los administradores no se les aplica.") {
        StateBox(schedules.loading && schedules.data == null, schedules.error, onRetry = { schedules.reload() }) {
            Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Todos los operadores", members.data.orEmpty().filter { it.role != "OWNER" }, member, { it.displayName.ifBlank { it.email } }, { member = it; message = null }, allowClear = "Todos los operadores")
                members.error?.let { Text("No se pudo cargar el equipo: $it", color = MaterialTheme.colorScheme.error) }
                Text(
                    when { current != null -> "Horario activo"; member != null -> "Sin horario propio: se le aplica el general"; else -> "Sin horario: se puede entrar a cualquier hora" },
                    style = MaterialTheme.typography.bodyMedium,
                )
                member?.let { m ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(m.id in readOnly.data.orEmpty(), { on -> scope.launch { message = api.setReadOnly(m.id, on).errorOrNull() ?: if (on) "Ahora solo puede consultar" else "Ya puede operar"; readOnly.reload() } }, enabled = readOnly.data != null)
                        Text("Solo consulta: ve los cobros y la bitácora, no cambia nada")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(m.id in cashiers.data.orEmpty(), { on -> scope.launch { message = api.setCashier(m.id, on).errorOrNull() ?: if (on) "Ya puede registrar pagos en caja" else "Ya no puede registrar pagos en caja"; cashiers.reload() } }, enabled = cashiers.data != null)
                        Text("Caja: puede registrar pagos en efectivo o por transferencia")
                    }
                }
                DAYS.forEachIndexed { i, label ->
                    val day = i + 1
                    val h = hours[day]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(h != null, { on -> if (on) hours[day] = "08:00" to "18:00" else hours.remove(day) })
                        Text(label, Modifier.width(92.dp))
                        if (h == null) Text("Sin acceso", color = MaterialTheme.colorScheme.onSurfaceVariant) else {
                            OutlinedTextField(h.first, { hours[day] = it to h.second }, Modifier.width(110.dp), singleLine = true, isError = !TIME.matches(h.first))
                            Text("a")
                            OutlinedTextField(h.second, { hours[day] = h.first to it }, Modifier.width(110.dp), singleLine = true, isError = !TIME.matches(h.second) || h.first >= h.second)
                        }
                    }
                }
                Text("Hora de Ecuador continental. Usa 23:59 para el final del día.", style = MaterialTheme.typography.bodySmall)
                message?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = valid, onClick = {
                        val body = AccessSchedule(member?.id, "America/Guayaquil", hours.toList().sortedBy { it.first }.map { (d, h) -> AccessWindow(d, h.first, h.second) })
                        run({ api.saveSchedule(body) }, "Horario guardado")
                    }) { Text("Guardar horario") }
                    if (current != null) OutlinedButton(onClick = { run({ api.removeSchedule(member?.id) }, "Horario retirado") }) { Text("Quitar horario") }
                }
            }
        }
    }
}

/** Lo que ve un operador fuera de su horario. El backend rechaza igualmente cualquier petición. */
@Composable
fun OutsideScheduleScreen(schedule: AccessSchedule?, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Column(Modifier.padding(24.dp).widthIn(max = 560.dp)) {
        Screen("Estás fuera de tu horario de acceso", "Si necesitas entrar ahora, pídeselo a un administrador de tu organización") {
            val windows = schedule?.windows.orEmpty()
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (windows.isEmpty()) Text("No tienes horas asignadas.")
                    windows.forEach { InfoRow(DAYS.getOrElse(it.day - 1) { "" }, "${it.from.take(5)} a ${it.to.take(5)}") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = onRetry) { Text("Volver a comprobar") }; OutlinedButton(onClick = onSignOut) { Text("Cerrar sesión") } }
        }
    }
}
