package org.stuvvion.stuvpayments.app.di

import io.ktor.client.HttpClient
import org.stuvvion.stuvpayments.app.core.auth.AuthApi
import org.stuvvion.stuvpayments.app.core.auth.SessionManager
import org.stuvvion.stuvpayments.app.core.auth.TokenStore
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.http.createApiHttpClient
import org.stuvvion.stuvpayments.app.core.http.createAuthHttpClient
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage
import org.stuvvion.stuvpayments.app.features.payments.PaymentsApi

/** Composición manual, sin framework. Cada plataforma aporta solo un [SecureStorage]. [apiClient] se sustituye en las pruebas. */
class AppContainer(val config: EnvironmentConfig, secureStorage: SecureStorage, apiClient: HttpClient? = null) {
    val auth = AuthApi(config, createAuthHttpClient(config))
    val session = SessionManager(auth = auth, tokenStore = TokenStore(secureStorage))
    val payments: PaymentsApi by lazy { PaymentsApi(apiClient ?: createApiHttpClient(config, session), config.authBaseUrl) }

    /** Revoca la sesión en Management y borra las credenciales locales. */
    suspend fun signOut() = session.signOut()
}
