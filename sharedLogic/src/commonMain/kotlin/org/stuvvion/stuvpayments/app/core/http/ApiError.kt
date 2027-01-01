package org.stuvvion.stuvpayments.app.core.http

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Errores: problem+json de Management y `{code, message}` de stuvpayments. */
@Serializable
class Problem(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val instance: String? = null,
    /** Errores de validación por campo (`errors` en el ProblemDetail del backend). */
    val errors: List<String>? = null,
    val code: String? = null,
    val message: String? = null,
)

sealed class ApiError {
    abstract val message: String

    data class Network(override val message: String) : ApiError()
    data object Timeout : ApiError() { override val message: String = "Tiempo de espera agotado" }
    data class Unauthorized(override val message: String) : ApiError()
    /** La organización limita el horario de acceso de esta persona. */
    data object OutsideSchedule : ApiError() { override val message: String = "Estás fuera de tu horario de acceso" }
    /** Se alcanzó el límite de tokens de IA del plan. */
    data object InsufficientTokens : ApiError() { override val message: String = "No quedan tokens de IA en tu plan este mes. El propietario puede cambiarlo en Manager" }
    data object AiUnavailable : ApiError() { override val message: String = "La IA no pudo responder. Inténtalo de nuevo" }
    data class Forbidden(override val message: String) : ApiError()
    data class NotFound(override val message: String) : ApiError()
    /** 409: `expectedVersion` desactualizada u otro conflicto. */
    data class Conflict(override val message: String) : ApiError()
    data class RateLimited(val retryAfterSeconds: Int?, override val message: String) : ApiError()
    data class Validation(override val message: String) : ApiError()
    data class Server(val status: Int, override val message: String) : ApiError()
    data class Unknown(val status: Int?, override val message: String) : ApiError()
}

sealed class ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>()
    data class Failure(val error: ApiError) : ApiResult<Nothing>()

    fun getOrNull(): T? = (this as? Success)?.value
}

val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true // enums desconocidos del backend caen al valor por defecto (UNKNOWN)
}

suspend fun HttpResponse.toApiError(): ApiError {
    val problem = runCatching { ApiJson.decodeFromString<Problem>(bodyAsText()) }.getOrNull()
    val code = status.value
    val base = problem?.detail ?: problem?.message?.let(::spanish) ?: problem?.title ?: "HTTP $code"
    val msg = problem?.errors?.takeIf { it.isNotEmpty() }?.let { "$base: ${it.joinToString("; ")}" } ?: base
    return when {
        code == 401 -> ApiError.Unauthorized(msg)
        problem?.code == "outside_schedule" -> ApiError.OutsideSchedule
        problem?.code == "insufficient_tokens" -> ApiError.InsufficientTokens
        problem?.code == "ai_unavailable" -> ApiError.AiUnavailable
        code == 403 -> ApiError.Forbidden(msg)
        code == 404 -> ApiError.NotFound(msg)
        code == 409 -> ApiError.Conflict(msg)
        code == 429 -> ApiError.RateLimited(headers[HttpHeaders.RetryAfter]?.toIntOrNull(), msg)
        code == 400 || code == 422 -> ApiError.Validation(msg)
        code in 500..599 -> ApiError.Server(code, msg)
        else -> ApiError.Unknown(code, msg)
    }
}

fun Throwable.toApiError(): ApiError = when (this) {
    is HttpRequestTimeoutException -> ApiError.Timeout
    else -> ApiError.Network(message ?: "Error de red")
}

/** Mensaje para la persona usuaria. Conflict y Validation conservan el detalle del backend (409 de versión, reglas de negocio). */
fun ApiError.userMessage(): String = when (this) {
    is ApiError.Network -> "Sin conexión con el servidor"
    ApiError.Timeout -> "El servidor tardó demasiado en responder"
    is ApiError.Unauthorized -> "Sesión no válida. Inicia sesión nuevamente"
    ApiError.OutsideSchedule, ApiError.InsufficientTokens, ApiError.AiUnavailable -> message
    is ApiError.Forbidden -> "No tienes permisos para esta operación"
    is ApiError.NotFound -> "Recurso no encontrado"
    is ApiError.Conflict -> if (message.startsWith("HTTP ")) "El registro cambió. Recarga e inténtalo de nuevo" else message
    is ApiError.RateLimited -> "Demasiadas solicitudes" + (retryAfterSeconds?.let { ". Reintenta en $it s" } ?: "")
    is ApiError.Validation -> message
    is ApiError.Server -> "Error del servidor ($status)"
    is ApiError.Unknown -> message
}

/** Mensajes de negocio de stuvpayments que una persona puede provocar. Los demás se muestran como llegan. */
private fun spanish(message: String): String = when {
    message == "another person must approve the batch" -> "Esta orden la preparaste tú: debe aprobarla otra persona con rol de propietario"
    message == "the batch was already downloaded" -> "Esa orden ya se descargó. Vuelve a abrirla para descargarla otra vez"
    message == "reference already exists" -> "Ya existe un cobro con esa referencia"
    message == "the alert is already reviewed" -> "Esa alerta ya está revisada"
    message.startsWith("note must have") -> "Escribe qué encontraste, entre 5 y 500 caracteres"
    message == "email is not valid" -> "Escribe un correo válido"
    message == "the claim is already answered" -> "Ese reclamo ya tiene respuesta"
    message.startsWith("answer must have") -> "La respuesta debe tener entre 10 y 2000 caracteres"
    message.startsWith("description must have") -> "Cuenta qué pasó en 10 a 2000 caracteres"
    message.startsWith("request must have") -> "Escribe qué pide la persona, hasta 500 caracteres"
    message.startsWith("claimant must have") -> "El nombre de quien reclama debe tener entre 3 y 100 caracteres"
    message.startsWith("contact must have") -> "Escribe un correo o un teléfono de 7 a 250 caracteres"
    message.startsWith("happenedOn must be") -> "La fecha del problema debe ser de los últimos cinco años, no futura"
    message == "buyer is required by this organization" -> "Tu organización exige identificar al cliente en cada cobro: completa los datos de la factura"
    message == "this receipt cannot be sent again" -> "Esa confirmación ya está en camino o ya se envió"
    message == "privacy url must be https://host/path" -> "Escribe una dirección completa que empiece con https://"
    message == "obligation is not pending" -> "El cobro ya no está pendiente"
    message == "payment is already refunded" -> "Ese pago ya se devolvió"
    message == "a refund is already in progress" -> "La devolución ya se pidió. Espera la confirmación de la pasarela antes de repetirla"
    message == "the payment gateway rejected the refund" -> "La pasarela rechazó la devolución. Revisa la transacción en su panel"
    message == "card payments are not enabled" -> "No hay una pasarela de pago activa. Revísala en Integraciones"
    message == "webhookSecret is required" || message == "webhookId is required" -> "Registra la dirección de avisos en la pasarela y escribe el dato que te entrega"
    message == "baseUrl must be an https PlacetoPay address" -> "La dirección del servicio debe ser la https que entrega PlacetoPay"
    message.endsWith(" is required") -> "Completa todos los datos de la pasarela"
    message.startsWith("receipt must have") -> "El número de recibo admite hasta 50 caracteres"
    message.startsWith("dates must cover") -> "Elige un período de 1 a 366 días"
    message == "too many active API keys" -> "Ya hay 10 claves activas. Revoca una antes de crear otra"
    message.startsWith("name must have") -> "El nombre debe tener entre 3 y 60 caracteres"
    message == "AI tokens are not on sale" -> "Los tokens de IA todavía no están a la venta"
    message == "email is not configured" -> "El envío de correos todavía no está configurado en el servidor"
    message == "too many reminders today" -> "Ya se enviaron tres recordatorios de este cobro en las últimas 24 horas"
    message == "body must include {enlace}" -> "El mensaje debe incluir {enlace}: ahí va la dirección de pago"
    message == "replyTo is not valid" -> "El correo para respuestas no es válido"
    message.startsWith("unknown field ") -> "No existe el campo ${message.removePrefix("unknown field ")}"
    message.startsWith("days must have") -> "Escribe de 1 a 10 días, entre -30 y 90"
    message.startsWith("subject must have") -> "El asunto debe tener entre 3 y 150 caracteres"
    message.startsWith("body must have") || message.startsWith("text must have") -> "El mensaje debe tener entre 20 y 3000 caracteres"
    message == "payerEmail is not valid" -> "El correo no es válido"
    message == "obligation is already paid" -> "El cobro ya está pagado"
    message == "this file was already imported" -> "Ese archivo ya se importó"
    message == "appKey is required" -> "Escribe la clave (App Key): es obligatoria al cambiar de cuenta o de ambiente"
    message == "invalid credential format" -> "El código o la clave tienen un formato no válido"
    message == "signerDocument is not valid" -> "El documento de identidad no es válido"
    message == "the text to sign has changed" -> "El cobro cambió. Vuelve a abrir la firma"
    message.startsWith("buyer.idNumber is not a valid") -> "El número de identificación no es válido. Revisa los dígitos"
    message.startsWith("buyer.") -> "Revisa el nombre y la dirección de la factura"
    message == "the invoice can no longer be changed" -> "La factura ya se emitió o el pago se devolvió: ya no se puede cambiar"
    message == "electronic invoicing is not available" -> "Facturación no responde o tu organización no la tiene contratada"
    message == "electronic invoicing is not configured" -> "El servidor todavía no está conectado con Facturación"
    message in setOf("the credit note is not issued yet", "the invoice does not need a credit note", "the invoice does not admit a credit note") -> "La nota de crédito cambió de estado. Actualiza la pantalla"
    message == "the issuer has no valid certificate" -> "Ese emisor no tiene un certificado de firma vigente. Cárgalo en Facturación"
    message == "unknown emission point" -> "Ese punto de emisión ya no está activo. Elige otro"
    message == "url must be https://host/path" -> "Escribe una dirección pública que empiece con https://"
    message == "this delivery cannot be sent again" -> "Ese aviso ya está en camino o sus datos se eliminaron"
    message == "file is empty" -> "El archivo está vacío"
    message.startsWith("header must be") -> "La primera línea debe ser: transaccion,bruto,neto,fecha"
    message.startsWith("line ") -> message.replace("line ", "Línea ").replace("expected 4 columns", "se esperan 4 columnas").replace("invalid amount", "importe no válido")
        .replace("invalid transaction", "transacción no válida").replace("invalid date", "fecha no válida (AAAA-MM-DD)").replace("amounts must satisfy", "debe cumplirse")
    else -> message
}
