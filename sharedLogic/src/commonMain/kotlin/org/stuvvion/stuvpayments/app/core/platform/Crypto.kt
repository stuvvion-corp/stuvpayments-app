package org.stuvvion.stuvpayments.app.core.platform

/** Bytes aleatorios criptográficamente seguros. */
expect fun secureRandomBytes(size: Int): ByteArray
