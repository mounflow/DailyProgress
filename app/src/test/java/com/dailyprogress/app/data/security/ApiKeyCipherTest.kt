package com.dailyprogress.app.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.spec.SecretKeySpec

/** 纯 JVM：固定的 AES 密钥。Android Keystore 那部分只在真机上跑（设计文档决定 18） */
class ApiKeyCipherTest {
    private val keyA: KeyProvider = KeyProvider { SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }
    private val keyB: KeyProvider = KeyProvider { SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES") }

    @Test fun `what is encrypted comes back`() {
        val cipher = ApiKeyCipher(keyA)
        for (plain in listOf("", "sk-abc123", "中文密钥", "🔑密码")) {
            val stored = cipher.encrypt(plain)
            if (plain.isNotEmpty()) assertFalse("库里不该出现明文：$stored", stored.contains(plain))
            assertEquals(plain, cipher.decrypt(stored))
        }
    }

    @Test fun `the same key encrypts differently twice`() {
        val cipher = ApiKeyCipher(keyA)
        assertNotEquals(cipher.encrypt("sk-abc"), cipher.encrypt("sk-abc"))
    }

    @Test fun `another key cannot read it`() {
        val stored = ApiKeyCipher(keyA).encrypt("sk-abc")
        try {
            ApiKeyCipher(keyB).decrypt(stored)
            fail("换了一把密钥不该解得开")
        } catch (e: GeneralSecurityException) {
        }
    }

    @Test fun `garbage is refused`() {
        val cipher = ApiKeyCipher(keyA)
        val junk = listOf("", "not base64 !!", Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3)), Base64.getEncoder().encodeToString(ByteArray(12)))
        for (bad in junk) {
            try {
                cipher.decrypt(bad)
                fail("应该拒绝：$bad")
            } catch (e: IllegalArgumentException) {
            }
        }
    }
}
