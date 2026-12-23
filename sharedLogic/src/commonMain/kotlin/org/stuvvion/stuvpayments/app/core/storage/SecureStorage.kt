package org.stuvvion.stuvpayments.app.core.storage

/**
 * Almacén de secretos por plataforma.
 * En escritorio, un archivo cifrado con una clave del llavero del sistema.
 */
interface SecureStorage {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

/** Memoria volátil: pruebas. */
class InMemorySecureStorage : SecureStorage {
    private val data = HashMap<String, String>()
    override fun get(key: String): String? = data[key]
    override fun put(key: String, value: String) { data[key] = value }
    override fun remove(key: String) { data.remove(key) }
}
