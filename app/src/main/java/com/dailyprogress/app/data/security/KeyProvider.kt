package com.dailyprogress.app.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** 加密 API Key 用的那把密钥从哪来。应用里是 Android Keystore；测试里是固定的密钥 */
fun interface KeyProvider { fun key(): SecretKey }

/** Android Keystore 里的一把 AES-256 密钥（GCM、不填填充），第一次用的时候生成。密钥出不了这台设备的安全硬件 */
object KeystoreKeyProvider : KeyProvider {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "dailyprogress_ai_key"

    // 同一时刻只能有一个线程生成：两把密钥先后写进同一个别名，先加密的数据就再也解不开了
    @Synchronized
    override fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
