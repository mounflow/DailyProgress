package com.dailyprogress.app.data.security

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * API Key 的加密和解密（设计 6.10）：AES-256-GCM，库里存“12 字节的 IV + 密文”的 Base64。
 * 解不开抛异常（换了一把密钥是 GeneralSecurityException，存的内容不是密文是 IllegalArgumentException）。
 */
class ApiKeyCipher(private val keys: KeyProvider) {
    private val random = SecureRandom()

    fun encrypt(plain: String): String {
        // 每次都用新的 IV：同一条密钥存两次，库里看起来也不一样
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val box = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, iv)) }
        val sealed = box.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv + sealed)
    }

    fun decrypt(stored: String): String {
        val all = Base64.getDecoder().decode(stored)
        require(all.size > IV_BYTES) { "存的内容不是完整的密文" }
        val box = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES)) }
        return String(box.doFinal(all, IV_BYTES, all.size - IV_BYTES), Charsets.UTF_8)
    }

    private companion object {
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
