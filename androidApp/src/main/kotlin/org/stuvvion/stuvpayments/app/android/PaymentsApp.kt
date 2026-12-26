package org.stuvvion.stuvpayments.app.android

import android.app.Activity
import android.app.Application
import java.lang.ref.WeakReference
import org.stuvvion.stuvpayments.app.core.config.AppEnvironment
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.di.AppContainer

/** La sesión vive lo que viva el proceso, no la pantalla. */
class PaymentsApp : Application() {
    private var current = WeakReference<Activity>(null)
    private val shared by lazy {
        AppContainer(
            EnvironmentConfig(AppEnvironment.parse(BuildConfig.ENVIRONMENT), BuildConfig.AUTH_BASE_URL, BuildConfig.API_BASE_URL),
            KeystoreStorage(this),
            biometrics = AndroidBiometrics { current.get() },
        )
    }

    fun container(activity: Activity): AppContainer {
        current = WeakReference(activity)
        return shared
    }
}
