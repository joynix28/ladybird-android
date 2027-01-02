// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.transfer

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A file that only opens with the code that it was closed with: AES-256 in GCM, with a key made from the code by PBKDF2.
 *
 * It begins with a name and a version, the salt of the key and the nonce, which all count for the seal.
 */
object SealedFile {
    const val ROUNDS = 600_000
    private val name = "Lagon 1\n".encodeToByteArray()
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    fun isOne(bytes: ByteArray): Boolean = bytes.size > name.size && bytes.copyOf(name.size).contentEquals(name)

    fun seal(content: ByteArray, code: TransferCode, random: SecureRandom = SecureRandom()): ByteArray {
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val header = name + salt + nonce
        return header + cipher(Cipher.ENCRYPT_MODE, code, salt, nonce, header).doFinal(content)
    }

    /** What is in the file, or null if the code is another one or the file was changed. */
    fun open(bytes: ByteArray, code: TransferCode): ByteArray? {
        val headerSize = name.size + SALT_SIZE + NONCE_SIZE
        if (!isOne(bytes) || bytes.size <= headerSize) return null
        val header = bytes.copyOf(headerSize)
        val salt = header.copyOfRange(name.size, name.size + SALT_SIZE)
        val nonce = header.copyOfRange(name.size + SALT_SIZE, headerSize)
        return try {
            cipher(Cipher.DECRYPT_MODE, code, salt, nonce, header).doFinal(bytes, headerSize, bytes.size - headerSize)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    private fun cipher(mode: Int, code: TransferCode, salt: ByteArray, nonce: ByteArray, header: ByteArray): Cipher {
        val secret = PBEKeySpec(code.characters.toCharArray(), salt, ROUNDS, KEY_BITS)
        val key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(secret).encoded, "AES")
        secret.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(header)
        }
    }
}
