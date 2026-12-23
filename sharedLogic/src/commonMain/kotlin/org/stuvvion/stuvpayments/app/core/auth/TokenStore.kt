package org.stuvvion.stuvpayments.app.core.auth

import org.stuvvion.stuvpayments.app.core.http.ApiJson
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage

class TokenStore(private val storage: SecureStorage) {
    fun load(): AuthTokens? =
        storage.get(KEY)?.let { runCatching { ApiJson.decodeFromString<AuthTokens>(it) }.getOrNull() }

    fun save(tokens: AuthTokens) = storage.put(KEY, ApiJson.encodeToString(AuthTokens.serializer(), tokens))

    fun clear() = storage.remove(KEY)

    private companion object { const val KEY = "auth.tokens" }
}
