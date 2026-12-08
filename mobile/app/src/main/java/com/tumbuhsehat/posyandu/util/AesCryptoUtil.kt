package com.tumbuhsehat.posyandu.util

import android.util.Base64
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

// AES-128-CBC with PKCS5/PKCS7 padding for sensitive medical PII & NIK transmission
object AesCryptoUtil {

    private const val ALGORITHM = "AES/CBC/PKCS5Padding"
    private const val RAW_KEY = "TumbuhSehatSecretKey16B"
    private const val RAW_IV = "TumbuhSehatIV16B!"

    private fun get16Bytes(str: String): ByteArray {
        val s = if (str.length < 16) str.padEnd(16, '0') else str.substring(0, 16)
        return s.toByteArray(StandardCharsets.UTF_8)
    }

    private val keySpec = SecretKeySpec(get16Bytes(RAW_KEY), "AES")
    private val ivSpec = IvParameterSpec(get16Bytes(RAW_IV))

    fun encrypt(plainText: String?): String? {
        if (plainText.isNullOrEmpty()) return plainText
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            plainText
        }
    }

    fun decrypt(encryptedBase64: String?): String? {
        if (encryptedBase64.isNullOrEmpty()) return encryptedBase64
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val decodedBytes = Base64.decode(encryptedBase64, Base64.NO_WRAP)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            encryptedBase64
        }
    }
}
