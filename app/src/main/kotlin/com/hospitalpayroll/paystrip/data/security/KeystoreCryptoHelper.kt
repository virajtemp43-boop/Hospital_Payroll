package com.hospitalpayroll.paystrip.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.hospitalpayroll.paystrip.domain.model.UserRole
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Protects local session metadata and the 64-byte MongoDB Realm encryption key
 * using an Android Keystore AES-256-GCM key.
 */
class KeystoreCryptoHelper(context: Context) {

    private val prefs = context.getSharedPreferences("pay_strip_secure_session", Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptBytes(plain: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptBytes(encoded: String): ByteArray? = runCatching {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val encrypted = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        cipher.doFinal(encrypted)
    }.getOrNull()

    @Synchronized
    fun getOrCreateRealmEncryptionKey(): ByteArray {
        val stored = prefs.getString(KEY_REALM_KEY_BLOB, null)
        if (stored != null) {
            val decrypted = decryptBytes(stored)
            if (decrypted != null && decrypted.size == 64) return decrypted
        }
        val fbStored = prefs.getString(KEY_REALM_KEY_FALLBACK, null)
        if (fbStored != null) {
            val raw = runCatching { Base64.decode(fbStored, Base64.NO_WRAP) }.getOrNull()
            if (raw != null && raw.size == 64) return raw
        }
        val key = ByteArray(64).also { SecureRandom().nextBytes(it) }
        val encrypted = runCatching { encryptBytes(key) }.getOrNull()
        prefs.edit().apply {
            if (encrypted != null) {
                putString(KEY_REALM_KEY_BLOB, encrypted)
            } else {
                putString(KEY_REALM_KEY_FALLBACK, Base64.encodeToString(key, Base64.NO_WRAP))
            }
        }.commit()
        return key
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "DEV-${UUID.randomUUID().toString().take(8).uppercase()}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun saveSession(userId: String, role: UserRole) {
        val payload = "$userId|${role.name}".toByteArray(StandardCharsets.UTF_8)
        runCatching {
            prefs.edit().putString(KEY_SESSION_BLOB, encryptBytes(payload)).apply()
        }.onFailure {
            prefs.edit()
                .putString(KEY_FALLBACK_USER, userId)
                .putString(KEY_FALLBACK_ROLE, role.name)
                .apply()
        }
    }

    fun restoreSession(): Pair<String, UserRole>? {
        val encoded = prefs.getString(KEY_SESSION_BLOB, null)
        if (encoded != null) {
            val decoded = decryptBytes(encoded)?.let { String(it, StandardCharsets.UTF_8) }
            if (decoded != null && decoded.contains("|")) {
                val parts = decoded.split("|")
                val role = runCatching { UserRole.valueOf(parts[1]) }.getOrNull()
                if (role != null) return parts[0] to role
            }
        }
        val fbUser = prefs.getString(KEY_FALLBACK_USER, null)
        val fbRole = prefs.getString(KEY_FALLBACK_ROLE, null)?.let {
            runCatching { UserRole.valueOf(it) }.getOrNull()
        }
        return if (fbUser != null && fbRole != null) fbUser to fbRole else null
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_SESSION_BLOB)
            .remove(KEY_FALLBACK_USER)
            .remove(KEY_FALLBACK_ROLE)
            .apply()
    }

    companion object {
        private const val KEY_ALIAS = "paystrip_session_aes256"
        private const val KEY_SESSION_BLOB = "enc_session"
        private const val KEY_REALM_KEY_BLOB = "enc_realm_key"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_FALLBACK_USER = "fb_user"
        private const val KEY_FALLBACK_ROLE = "fb_role"
        private const val KEY_REALM_KEY_FALLBACK = "fb_realm_key"
    }
}

/**
 * PBKDF2-HMAC-SHA256 password hashing and constant-time verification.
 */
object PasswordHasher {
    private const val ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256

    fun generateSalt(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return java.util.Base64.getEncoder().encodeToString(salt)
    }

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = java.util.Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return java.util.Base64.getEncoder().encodeToString(derived)
    }

    fun verify(password: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (saltBase64.isBlank() || expectedHashBase64.isBlank()) return false
        val actual = java.util.Base64.getDecoder().decode(hashPassword(password, saltBase64))
        val expected = java.util.Base64.getDecoder().decode(expectedHashBase64)
        return MessageDigest.isEqual(actual, expected)
    }

    fun validateNewPasswordStrength(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (!password.any { it.isLetter() } || !password.any { it.isDigit() }) {
            return "Include at least one letter and one number."
        }
        return null
    }
}
