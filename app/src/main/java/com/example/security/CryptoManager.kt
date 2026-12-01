package com.example.security

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Handles password hashing (PBKDF2-HMAC-SHA256), AES-256-GCM encryption at rest
 * for sensitive integration tokens (Telegram Bot tokens, Meta CAPI tokens),
 * masking for UI/logs, and cryptographically secure random tokens.
 */
class CryptoManager(private val context: Context) {

    private val secureRandom = SecureRandom()

    private val masterKey: SecretKey by lazy {
        loadOrCreateMasterKey()
    }

    private fun loadOrCreateMasterKey(): SecretKey {
        // Store a 256-bit AES key in app-private internal storage (never public/external, never logged).
        // Works seamlessly across Android devices and Robolectric JVM tests without crashing on Keystore unavailability.
        val keyDir = File(context.filesDir, ".ps_keystore").apply { mkdirs() }
        val keyFile = File(keyDir, "aes_master.key")
        val keyBytes = if (keyFile.exists() && keyFile.length() == 32L) {
            keyFile.readBytes()
        } else {
            ByteArray(32).also {
                secureRandom.nextBytes(it)
                keyFile.writeBytes(it)
                keyFile.setReadable(false, false)
                keyFile.setReadable(true, true)
                keyFile.setWritable(false, false)
                keyFile.setWritable(true, true)
            }
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    fun hashPassword(password: String): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iterations = 120_000
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        spec.clearPassword()
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(hash, Base64.NO_WRAP)
        return "pbkdf2_sha256$$iterations$$saltB64$$hashB64"
    }

    fun verifyPassword(password: String, storedHash: String): Boolean {
        val parts = storedHash.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2_sha256") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return false
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, expected.size * 8)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val actual = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return MessageDigest.isEqual(expected, actual)
    }

    fun encryptSecret(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return "enc_v1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptSecret(encrypted: String?): String {
        if (encrypted.isNullOrBlank()) return ""
        if (!encrypted.startsWith("enc_v1:")) return ""
        return runCatching {
            val combined = Base64.decode(encrypted.removePrefix("enc_v1:"), Base64.NO_WRAP)
            if (combined.size <= 12) return ""
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun maskSecret(secret: String?): String {
        if (secret.isNullOrBlank()) return ""
        val clean = secret.trim()
        return when {
            clean.length <= 4 -> "••••"
            clean.length <= 10 -> "••••••${clean.takeLast(2)}"
            else -> "${clean.take(3)}••••••••${clean.takeLast(4)}"
        }
    }

    fun generateSecureToken(byteLength: Int = 24): String {
        val bytes = ByteArray(byteLength).also { secureRandom.nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateShortCode(digits: Int = 6): String {
        val sb = StringBuilder(digits)
        repeat(digits) { sb.append(secureRandom.nextInt(10)) }
        return sb.toString()
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
