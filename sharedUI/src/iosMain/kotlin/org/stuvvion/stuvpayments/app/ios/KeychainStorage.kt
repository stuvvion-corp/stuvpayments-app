@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.stuvvion.stuvpayments.app.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import org.stuvvion.stuvpayments.app.core.storage.SecureStorage
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleWhenUnlockedThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** Llavero de iOS: cifrado por el sistema, solo en este equipo y con el teléfono desbloqueado. */
class KeychainStorage(private val service: String) : SecureStorage {
    /** Arma la consulta, la usa y libera lo que retuvo. */
    private fun <T> query(key: String, value: String? = null, read: Boolean = false, use: (CFDictionaryRef?) -> T): T {
        val dictionary = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val retained = listOfNotNull(
            CFBridgingRetain(service), CFBridgingRetain(key), value?.let { CFBridgingRetain((it as NSString).dataUsingEncoding(NSUTF8StringEncoding)) },
        )
        CFDictionarySetValue(dictionary, kSecClass, kSecClassGenericPassword)
        CFDictionarySetValue(dictionary, kSecAttrService, retained[0])
        CFDictionarySetValue(dictionary, kSecAttrAccount, retained[1])
        if (value != null) {
            CFDictionarySetValue(dictionary, kSecValueData, retained[2])
            CFDictionarySetValue(dictionary, kSecAttrAccessible, kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
        }
        if (read) CFDictionarySetValue(dictionary, kSecReturnData, kCFBooleanTrue)
        return try { use(dictionary) } finally {
            CFRelease(dictionary)
            retained.forEach { CFRelease(it) }
        }
    }

    override fun get(key: String): String? = query(key, read = true) { q ->
        memScoped {
            val result = alloc<CFTypeRefVar>()
            if (SecItemCopyMatching(q, result.ptr) != errSecSuccess) null
            else (CFBridgingRelease(result.value) as? NSData)?.let { NSString.create(it, NSUTF8StringEncoding) as String? }
        }
    }

    override fun put(key: String, value: String) {
        remove(key)
        query(key, value) { SecItemAdd(it, null) }
    }

    override fun remove(key: String) { query(key) { SecItemDelete(it) } }
}
