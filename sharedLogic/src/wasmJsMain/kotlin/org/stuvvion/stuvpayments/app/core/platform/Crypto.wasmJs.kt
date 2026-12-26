package org.stuvvion.stuvpayments.app.core.platform

@OptIn(ExperimentalWasmJsInterop::class)
private fun randomByte(): Int = js("crypto.getRandomValues(new Uint8Array(1))[0]")

actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size) { randomByte().toByte() }
