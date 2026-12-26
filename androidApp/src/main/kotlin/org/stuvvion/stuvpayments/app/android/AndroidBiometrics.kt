package org.stuvvion.stuvpayments.app.android

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.stuvvion.stuvpayments.app.core.lock.Biometrics

/** Huella o rostro, comprobados por Android. [activity] es la pantalla que está a la vista. */
class AndroidBiometrics(private val activity: () -> Activity?) : Biometrics {
    override val name = "huella o rostro"

    @Suppress("DEPRECATION")
    override suspend fun available(): Boolean {
        val manager = activity()?.getSystemService(BiometricManager::class.java) ?: return false
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) else manager.canAuthenticate()
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    override suspend fun verify(reason: String): Boolean = withContext(Dispatchers.Main) {
        val screen = activity() ?: return@withContext false
        suspendCancellableCoroutine { result ->
            val cancel = CancellationSignal()
            result.invokeOnCancellation { cancel.cancel() }
            BiometricPrompt.Builder(screen)
                .setTitle("STUVVION Payments")
                .setDescription("Confirma para $reason")
                .setNegativeButton("Cancelar", screen.mainExecutor) { _, _ -> if (result.isActive) result.resume(false) }
                .build()
                .authenticate(cancel, screen.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { if (result.isActive) result.resume(true) }
                    override fun onAuthenticationError(code: Int, message: CharSequence?) { if (result.isActive) result.resume(false) }
                })
        }
    }
}
