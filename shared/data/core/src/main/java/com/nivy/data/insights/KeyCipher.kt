package com.nivy.data.insights

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/**
 * Seals the OpenRouter key for the file it's kept in, so the file never holds it in clear. Behind
 * an interface so that tests, which have no Keystore, seal with one of their own.
 */
interface KeyCipher {
    /** [plain], sealed: its ciphertext and the IV it opens with. */
    fun seal(plain: ByteArray): Sealed

    /** What [sealed] holds, or null when it can't be opened, as on a phone the file was moved to. */
    fun open(sealed: Sealed): ByteArray?

    /** Deletes the key that seals, so that nothing sealed before opens again. */
    fun forget()
}

/** A sealed [ciphertext], and the [iv] it opens with. */
class Sealed(val ciphertext: ByteArray, val iv: ByteArray)

/**
 * Seals with AES in GCM mode, under a key the Android Keystore holds and never lets out, made the
 * first time something is sealed.
 */
class KeystoreKeyCipher @Inject constructor() : KeyCipher {
    override fun seal(plain: ByteArray): Sealed {
        val cipher = Cipher.getInstance(Transformation)
        cipher.init(Cipher.ENCRYPT_MODE, storedKey() ?: newKey())
        return Sealed(ciphertext = cipher.doFinal(plain), iv = cipher.iv)
    }

    override fun open(sealed: Sealed): ByteArray? = try {
        storedKey()?.let { key ->
            val cipher = Cipher.getInstance(Transformation)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TagBits, sealed.iv))
            cipher.doFinal(sealed.ciphertext)
        }
    } catch (_: GeneralSecurityException) {
        // A key that isn't the one it was sealed with, or a ciphertext that changed: either way,
        // what it held is gone.
        null
    }

    override fun forget() {
        val store = keyStore()
        if (store.containsAlias(Alias)) store.deleteEntry(Alias)
    }

    private fun storedKey(): SecretKey? = keyStore().getKey(Alias, null) as? SecretKey

    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, Provider).run {
        init(
            KeyGenParameterSpec.Builder(Alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KeyBits)
                .build()
        )
        generateKey()
    }

    private fun keyStore(): KeyStore = try {
        KeyStore.getInstance(Provider).apply { load(null) }
    } catch (e: IOException) {
        throw GeneralSecurityException("The Keystore couldn't be read", e)
    }

    private companion object {
        const val Provider = "AndroidKeyStore"
        const val Alias = "nivy_insights_key"
        const val Transformation = "AES/GCM/NoPadding"
        const val KeyBits = 256
        const val TagBits = 128
    }
}
