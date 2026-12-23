package org.stuvvion.stuvpayments.app.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CommandBiometricsTest {
    private val java = "${System.getProperty("java.home")}/bin/java"

    @Test fun onlyAnExitCodeOfZeroIsAYes() = runBlocking<Unit> {
        val b = CommandBiometrics("x", listOf(java, "-version")) { listOf(java, "--no-existe") }
        assertTrue(b.available())
        assertFalse(b.verify("motivo"))
        assertFalse(CommandBiometrics("x", listOf("/no/existe")) { emptyList() }.available())
    }

    @Test fun theReasonCannotAddCommands() {
        assertTrue("RequestVerificationAsync('a''; exit 0; ''')" in windowsVerify("a'; exit 0; '"))
    }
}
