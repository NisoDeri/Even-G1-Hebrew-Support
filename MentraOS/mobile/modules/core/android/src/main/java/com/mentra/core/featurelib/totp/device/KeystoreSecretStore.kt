package com.mentra.core.featurelib.totp.device

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mentra.core.featurelib.totp.SecretStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-only [SecretStore]: each TOTP secret is encrypted with an AES-256-GCM key that never leaves
 * the Android Keystore, and the ciphertext (IV + data) is kept in a private SharedPreferences file.
 * No unit tests (needs a device); keep it small.
 */
class KeystoreSecretStore(context: Context) : SecretStore {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    @Synchronized
    override fun put(id: String, secret: ByteArray) {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key())
        val blob = c.iv + c.doFinal(secret)
        prefs.edit().putString(id, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
    }

    @Synchronized
    override fun get(id: String): ByteArray? {
        val b64 = prefs.getString(id, null) ?: return null
        val blob = Base64.decode(b64, Base64.NO_WRAP)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, IV_LEN))
        return c.doFinal(blob, IV_LEN, blob.size - IV_LEN)
    }

    @Synchronized
    override fun remove(id: String) { prefs.edit().remove(id).apply() }

    @Synchronized
    override fun ids(): Set<String> = prefs.all.keys.toSet()

    private companion object {
        const val PREFS = "featurelib_totp_secrets"
        const val ALIAS = "featurelib_totp_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
    }
}
