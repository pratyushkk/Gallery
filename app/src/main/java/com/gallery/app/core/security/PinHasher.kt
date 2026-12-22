package com.gallery.app.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hashes and verifies Locker PINs using salted PBKDF2-HMAC-SHA256
 * with constant-time comparison.
 */
object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val SEPARATOR = ":"

    fun hashPin(pin: String, salt: ByteArray = generateSalt()): String {
        val hash = deriveKey(pin, salt, ITERATIONS, KEY_LENGTH_BITS)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hashB64 = Base64.getEncoder().encodeToString(hash)
        return "$ITERATIONS$SEPARATOR$saltB64$SEPARATOR$hashB64"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (pin.isEmpty() || storedHash.isEmpty()) return false
        val parts = storedHash.split(SEPARATOR)
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull() ?: return false
        if (iterations <= 0) return false
        return try {
            val salt = Base64.getDecoder().decode(parts[1])
            val expectedHash = Base64.getDecoder().decode(parts[2])
            val actualHash = deriveKey(pin, salt, iterations, expectedHash.size * 8)
            MessageDigest.isEqual(expectedHash, actualHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return salt
    }

    private fun deriveKey(
        pin: String,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int
    ): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, keyLengthBits)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
