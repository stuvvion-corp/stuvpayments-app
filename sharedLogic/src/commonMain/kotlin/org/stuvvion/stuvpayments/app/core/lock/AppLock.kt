package org.stuvvion.stuvpayments.app.core.lock

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage
import org.stuvvion.stuvpayments.app.core.time.nowMillis

/** Lector de huella del equipo. La comprobación la hace el sistema operativo: la app solo recibe sí o no. */
interface Biometrics {
    /** Nombre que conoce la persona, por ejemplo "Touch ID". */
    val name: String
    suspend fun available(): Boolean
    suspend fun verify(reason: String): Boolean
}

object NoBiometrics : Biometrics {
    override val name = ""
    override suspend fun available() = false
    override suspend fun verify(reason: String) = false
}

/**
 * Bloqueo de la app en este equipo, voluntario y por persona. Se bloquea al abrirla, tras [idleMillis] sin uso o a mano.
 * Protege una sesión ya iniciada; no sustituye al inicio de sesión, y siempre se puede entrar con la contraseña.
 */
class AppLock(private val storage: SecureStorage, val biometrics: Biometrics, private val now: () -> Long = ::nowMillis, private val idleMillis: Long = 10 * 60_000L) {
    private val _enabledFor = MutableStateFlow(storage.get(KEY))
    /** Usuario que lo activó en este equipo. */
    val enabledFor: StateFlow<String?> = _enabledFor.asStateFlow()
    private val _locked = MutableStateFlow(true)
    /** Solo cuenta para [enabledFor]. */
    val locked: StateFlow<Boolean> = _locked.asStateFlow()
    private var lastUse = now()

    /** Pide la huella antes de activarlo, para comprobar que funciona. */
    suspend fun enable(userId: String): Boolean {
        if (!biometrics.verify("activar el acceso con huella")) return false
        storage.put(KEY, userId)
        opened()
        _enabledFor.value = userId
        return true
    }

    fun disable() { storage.remove(KEY); _enabledFor.value = null }

    suspend fun unlock(): Boolean = biometrics.verify("entrar en STUVVION Payments").also { if (it) opened() }

    /** La persona acaba de identificarse, con huella o contraseña. */
    fun opened() { lastUse = now(); _locked.value = false }
    fun lock() { _locked.value = true }
    /** Movimiento del puntero o tecla. Si ya pasó el plazo (el equipo estuvo suspendido), bloquea en vez de renovarlo. */
    fun used() { lockIfIdle(); if (!_locked.value) lastUse = now() }
    fun lockIfIdle() { if (now() - lastUse >= idleMillis) lock() }

    private companion object { const val KEY = "biometric-lock-user" }
}
