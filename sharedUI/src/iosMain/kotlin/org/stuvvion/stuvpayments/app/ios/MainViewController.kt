package org.stuvvion.stuvpayments.app.ios

import androidx.compose.ui.window.ComposeUIViewController
import org.stuvvion.stuvpayments.app.App
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.di.AppContainer
import platform.Foundation.NSBundle
import platform.UIKit.UIViewController

private val container by lazy {
    // Valores de Info.plist, que salen de los ajustes del proyecto (iosApp/project.yml).
    fun setting(name: String) = NSBundle.mainBundle.objectForInfoDictionaryKey(name) as? String ?: ""
    AppContainer(
        EnvironmentConfig(AppEnvironment.parse(setting("StuvvionEnvironment")), setting("StuvvionAuthBaseUrl"), setting("StuvvionApiBaseUrl")),
        KeychainStorage("org.stuvvion.payments"),
        biometrics = TouchAndFaceId(),
    )
}

/** Lo que muestra la app de Swift. */
fun MainViewController(): UIViewController = ComposeUIViewController { App(container) }
