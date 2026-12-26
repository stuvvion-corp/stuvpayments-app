package org.stuvvion.stuvpayments.app.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.browser.sessionStorage
import org.stuvvion.stuvpayments.app.App
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage
import org.stuvvion.stuvpayments.app.di.AppContainer
import org.w3c.dom.get
import org.w3c.dom.set

/**
 * La sesión dura lo que la pestaña: al cerrarla se borra. El navegador no ofrece un almacén cifrado como el de los equipos,
 * así que no se guarda nada de un día para otro.
 */
private object TabStorage : SecureStorage {
    override fun get(key: String): String? = sessionStorage[key]
    override fun put(key: String, value: String) { sessionStorage[key] = value }
    override fun remove(key: String) = sessionStorage.removeItem(key)
}

/** Lo que el instalador de escritorio lleva dentro, aquí va en las etiquetas meta de index.html. */
private fun setting(name: String): String = document.querySelector("meta[name='stuvvion-$name']")?.getAttribute("content").orEmpty()

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val container = AppContainer(EnvironmentConfig(AppEnvironment.parse(setting("environment")), setting("auth-url"), setting("api-url")), TabStorage)
    ComposeViewport(document.body!!) { App(container) }
}
