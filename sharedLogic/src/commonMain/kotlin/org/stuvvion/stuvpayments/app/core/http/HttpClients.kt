package org.stuvvion.stuvpayments.app.core.http

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.plugin
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import org.stuvvion.stuvpayments.app.core.auth.SessionManager
import org.stuvvion.stuvpayments.app.core.auth.b64url
import org.stuvvion.stuvpayments.app.core.config.EnvironmentConfig
import org.stuvvion.stuvpayments.app.core.platform.secureRandomBytes

private val CorrelationId = createClientPlugin("CorrelationId") {
    onRequest { request, _ ->
        // Formato válido para el backend: [A-Za-z0-9._-]{1,64}
        request.headers.append("X-Correlation-Id", b64url(secureRandomBytes(12)))
    }
}

private fun HttpClientConfig<*>.configureCommon(config: EnvironmentConfig) {
    expectSuccess = false
    install(ContentNegotiation) { json(ApiJson) }
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 30_000
    }
    if (!config.isProd) {
        // Solo URL/estado; nunca cuerpos ni Authorization (los cuerpos del endpoint de token contienen secretos).
        install(Logging) {
            logger = object : Logger { override fun log(message: String) { println("[http] $message") } }
            level = LogLevel.INFO
            sanitizeHeader { it.equals(HttpHeaders.Authorization, ignoreCase = true) }
        }
    }
}

/** Client without Bearer: public authentication endpoints (login, refresh, recovery). */
fun createAuthHttpClient(config: EnvironmentConfig): HttpClient = HttpClient { configureCommon(config) }

/** Cliente de la API del producto: URL base por ambiente y token de Management. */
fun createApiHttpClient(config: EnvironmentConfig, session: SessionManager): HttpClient = HttpClient {
    configureCommon(config)
    install(DefaultRequest) {
        url(config.apiBaseUrl + "/")
        headers.append(HttpHeaders.Accept, "application/json")
    }
    install(CorrelationId)
}.withSession(session)

/**
 * Pide el token a la sesión en cada petición y, ante un 401, lo renueva y repite una vez.
 * No se usa el plugin Auth de Ktor porque guarda el token en memoria: al cerrar sesión y entrar otra persona, seguiría enviando el de la primera.
 */
fun HttpClient.withSession(session: SessionManager): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val token = session.currentTokens()?.accessToken
        if (token != null) request.headers[HttpHeaders.Authorization] = "Bearer $token"
        val call = execute(request)
        if (call.response.status != HttpStatusCode.Unauthorized) return@intercept call
        val renewed = session.refreshAfterUnauthorized(token)?.accessToken?.takeIf { it != token } ?: return@intercept call
        request.headers[HttpHeaders.Authorization] = "Bearer $renewed"
        execute(request)
    }
}

suspend fun <T> safeApiCall(decode: suspend (HttpResponse) -> T, request: suspend () -> HttpResponse): ApiResult<T> =
    try {
        val response = request()
        if (response.status.isSuccess()) ApiResult.Success(decode(response)) else ApiResult.Failure(response.toApiError())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        ApiResult.Failure(e.toApiError())
    }

/** Uso: `client.callApi<OrganizationPage> { get("api/v1/organizations") }` (rutas relativas, sin "/" inicial). */
suspend inline fun <reified T> HttpClient.callApi(crossinline request: suspend HttpClient.() -> HttpResponse): ApiResult<T> =
    safeApiCall({ it.body<T>() }) { request() }
