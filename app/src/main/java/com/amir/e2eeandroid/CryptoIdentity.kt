package com.amir.e2eeandroid

import android.content.Context
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.goterl.lazysodium.SodiumAndroid
import com.goterl.lazysodium.LazySodiumAndroid
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * PyNaCl-compatible crypto_box_seal (SealedBox) identity.
 * The private key is encrypted at rest with an Android Keystore AES-GCM key.
 */
class CryptoIdentity(context: Context) {
    private val prefs = context.getSharedPreferences("e2ee_identity", Context.MODE_PRIVATE)
    private val sodium = LazySodiumAndroid(SodiumAndroid())
    private val alias = "e2ee_identity_wrapping_key"

    val userId: String
    val publicKey: ByteArray
    private val secretKey: ByteArray

    init {
        userId = prefs.getString("user_id", null) ?: java.util.UUID.randomUUID().toString()
        val savedPublic = prefs.getString("public_key", null)
        val savedCipher = prefs.getString("secret_cipher", null)
        val savedIv = prefs.getString("secret_iv", null)

        if (savedPublic != null && savedCipher != null && savedIv != null) {
            publicKey = Base64.decode(savedPublic, Base64.NO_WRAP)
            secretKey = decryptSecret(
                Base64.decode(savedCipher, Base64.NO_WRAP),
                Base64.decode(savedIv, Base64.NO_WRAP)
            )
        } else {
            val pk = ByteArray(32)
            val sk = ByteArray(32)
            check(sodium.cryptoBoxKeypair(pk, sk)) { "Could not generate encryption keys" }
            publicKey = pk
            secretKey = sk
            val encrypted = encryptSecret(sk)
            prefs.edit()
                .putString("user_id", userId)
                .putString("public_key", Base64.encodeToString(pk, Base64.NO_WRAP))
                .putString("secret_cipher", Base64.encodeToString(encrypted.first, Base64.NO_WRAP))
                .putString("secret_iv", Base64.encodeToString(encrypted.second, Base64.NO_WRAP))
                .apply()
        }
        prefs.edit().putString("user_id", userId).apply()
    }

    fun publicKeyBase64(): String = Base64.encodeToString(publicKey, Base64.NO_WRAP)

    fun seal(message: String, recipientPublicKeyBase64: String): String {
        val recipient = Base64.decode(recipientPublicKeyBase64, Base64.NO_WRAP)
        require(recipient.size == 32) { "Invalid recipient public key" }
        val plain = message.toByteArray(Charsets.UTF_8)
        val cipher = ByteArray(plain.size + 48)
        check(sodium.cryptoBoxSeal(cipher, plain, plain.size.toLong(), recipient)) {
            "Encryption failed"
        }
        return Base64.encodeToString(cipher, Base64.NO_WRAP)
    }

    fun open(ciphertextBase64: String): String {
        val cipher = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        require(cipher.size >= 48) { "Invalid sealed message" }
        val plain = ByteArray(cipher.size - 48)
        check(sodium.cryptoBoxSealOpen(plain, cipher, cipher.size.toLong(), publicKey, secretKey)) {
            "Message could not be decrypted by this identity"
        }
        return String(plain, Charsets.UTF_8)
    }

    private fun getWrappingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encryptSecret(secret: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getWrappingKey())
        return Pair(cipher.doFinal(secret), cipher.iv)
    }

    private fun decryptSecret(cipherText: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getWrappingKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }
}
