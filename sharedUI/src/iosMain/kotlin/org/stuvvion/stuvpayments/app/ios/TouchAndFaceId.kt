@file:OptIn(ExperimentalForeignApi::class)

package org.stuvvion.stuvpayments.app.ios

import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import org.stuvvion.stuvpayments.app.core.lock.Biometrics
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthenticationWithBiometrics

/** Face ID o Touch ID. Cada comprobación usa un contexto nuevo. */
class TouchAndFaceId : Biometrics {
    override val name = "Face ID o Touch ID"

    override suspend fun available(): Boolean = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, null)

    override suspend fun verify(reason: String): Boolean = suspendCancellableCoroutine { result ->
        val context = LAContext()
        result.invokeOnCancellation { context.invalidate() }
        context.evaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, "Confirma para $reason") { ok, _ -> if (result.isActive) result.resume(ok) }
    }
}
