package org.stuvvion.stuvpayments.app.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvpayments.app.core.lock.AppLock
import org.stuvvion.stuvpayments.app.core.lock.Biometrics
import org.stuvvion.stuvpayments.app.core.storage.InMemorySecureStorage

class AppLockTest {
    private class Reader(var answer: Boolean) : Biometrics {
        override val name = "Lector"
        override suspend fun available() = true
        override suspend fun verify(reason: String) = answer
    }

    @Test fun onlyAVerifiedFingerprintEnablesAndUnlocks() = runTest {
        val storage = InMemorySecureStorage(); val reader = Reader(false)
        val first = AppLock(storage, reader)
        assertFalse(first.enable("ana")); assertEquals(null, first.enabledFor.value)
        reader.answer = true
        assertTrue(first.enable("ana")); assertFalse(first.locked.value)

        val reopened = AppLock(storage, reader)
        assertEquals("ana", reopened.enabledFor.value); assertTrue(reopened.locked.value)
        reader.answer = false; assertFalse(reopened.unlock()); assertTrue(reopened.locked.value)
        reader.answer = true; assertTrue(reopened.unlock()); assertFalse(reopened.locked.value)
        reopened.disable(); assertEquals(null, AppLock(storage, reader).enabledFor.value)
    }

    @Test fun itLocksWhenNobodyUsesIt() {
        var time = 0L
        val lock = AppLock(InMemorySecureStorage(), Reader(true), { time }, idleMillis = 100)
        lock.opened()
        time = 90; lock.used(); time = 180; lock.lockIfIdle(); assertFalse(lock.locked.value)
        time = 300; lock.used(); assertTrue(lock.locked.value)
    }
}
