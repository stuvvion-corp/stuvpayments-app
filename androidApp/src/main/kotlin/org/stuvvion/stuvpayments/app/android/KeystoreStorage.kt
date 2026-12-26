package org.stuvvion.stuvpayments.app.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage

/** AES-256-GCM con una clave que no sale del almacén de claves de Android. Un dato que no se puede leer se descarta. */
class KeystoreStorage(context: Context) : SecureStorage {
    private val preferences = context.getSharedPreferences("secure", Context.MODE_PRIVATE)
    private val secret: SecretKey by lazy {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    @Synchronized
    override fun get(key: String): String? {
        val stored = preferences.getString(key, null) ?: return null
        return try {
            val raw = Base64.Default.decode(stored)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, raw, 0, IV_SIZE)); updateAAD(key.encodeToByteArray()) }
            cipher.doFinal(raw, IV_SIZE, raw.size - IV_SIZE).decodeToString()
        } catch (e: Exception) {
            remove(key)
            null
        }
    }

    @Synchronized
    override fun put(key: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secret); updateAAD(key.encodeToByteArray()) }
        preferences.edit().putString(key, Base64.Default.encode(cipher.iv + cipher.doFinal(value.encodeToByteArray()))).apply()
    }

    @Synchronized
    override fun remove(key: String) { preferences.edit().remove(key).apply() }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "stuvpayments-session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
