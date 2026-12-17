package com.nivy.data.insights

import java.security.GeneralSecurityException

/**
 * A [KeyCipher] for tests, which have no Keystore. It seals by flipping bits, so what it seals
 * never reads as it was, and it can refuse, or lose its key as a phone the app's files were moved
 * to has.
 */
class FakeKeyCipher : KeyCipher {
    /** Whether sealing fails, as a Keystore that refuses does. */
    var refuses = false

    /** How many times its key was deleted. */
    var forgotten = 0
        private set

    // Whether the key what was sealed opens with is still there.
    private var hasKey = false

    override fun seal(plain: ByteArray): Sealed {
        if (refuses) throw GeneralSecurityException("The Keystore refused")
        hasKey = true
        return Sealed(ciphertext = plain.flipped(), iv = Iv.copyOf())
    }

    override fun open(sealed: Sealed): ByteArray? =
        if (hasKey && sealed.iv.contentEquals(Iv)) sealed.ciphertext.flipped() else null

    override fun forget() {
        hasKey = false
        forgotten++
    }

    /** Loses the key, as a new phone does, without counting it as forgotten. */
    fun loseKey() {
        hasKey = false
    }

    private fun ByteArray.flipped(): ByteArray = ByteArray(size) { (this[it].toInt() xor Mask).toByte() }

    private companion object {
        const val Mask = 0x5A
        val Iv = ByteArray(12) { it.toByte() }
    }
}
