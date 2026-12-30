package com.yangyx.AnchorTerm.security

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted key-value vault storing session passwords, private keys, key passphrases, and salted
 * PIN hash. No plaintext secret is ever persisted to Room or SharedPreferences.
 */
class SecretVault(
    context: Context,
    private val cipher: KeystoreCipher = KeystoreCipher()
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSessionPassword(sessionId: String, password: String) {
        if (password.isEmpty()) {
            removeSessionPassword(sessionId)
            return
        }
        putEncrypted("pwd_$sessionId", password)
    }

    fun getSessionPassword(sessionId: String): String? = getDecrypted("pwd_$sessionId")

    fun removeSessionPassword(sessionId: String) {
        prefs.edit().remove("pwd_$sessionId").apply()
    }

    fun saveCredentialPassword(credentialId: String, password: String) {
        if (password.isEmpty()) {
            removeCredentialPassword(credentialId)
            return
        }
        putEncrypted("cred_pwd_$credentialId", password)
    }

    fun getCredentialPassword(credentialId: String): String? = getDecrypted("cred_pwd_$credentialId")

    fun hasCredentialPassword(credentialId: String): Boolean = prefs.contains("cred_pwd_$credentialId")

    fun removeCredentialPassword(credentialId: String) {
        prefs.edit().remove("cred_pwd_$credentialId").apply()
    }

    fun savePrivateKey(keyId: String, privateKeyPem: String) {
        putEncrypted("priv_$keyId", privateKeyPem)
    }

    fun getPrivateKey(keyId: String): String? = getDecrypted("priv_$keyId")

    fun saveKeyPassphrase(keyId: String, passphrase: String) {
        if (passphrase.isEmpty()) {
            prefs.edit().remove("pass_$keyId").apply()
            return
        }
        putEncrypted("pass_$keyId", passphrase)
    }

    fun getKeyPassphrase(keyId: String): String? = getDecrypted("pass_$keyId")

    fun removeKeySecrets(keyId: String) {
        prefs.edit()
            .remove("priv_$keyId")
            .remove("pass_$keyId")
            .apply()
    }

    fun saveMacroValue(macroId: String, value: String) {
        if (value.isEmpty()) {
            removeMacroValue(macroId)
            return
        }
        putEncrypted("macro_val_$macroId", value)
    }

    fun getMacroValue(macroId: String): String? = getDecrypted("macro_val_$macroId")

    fun hasMacroValue(macroId: String): Boolean = prefs.contains("macro_val_$macroId")

    fun removeMacroValue(macroId: String) {
        prefs.edit().remove("macro_val_$macroId").apply()
    }

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        val record = "${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(hash, Base64.NO_WRAP)}"
        putEncrypted(KEY_PIN_HASH, record)
        resetFailedPinAttempts()
    }

    fun hasPin(): Boolean = prefs.contains(KEY_PIN_HASH)

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_FAILED_ATTEMPTS)
            .remove(KEY_LOCKOUT_UNTIL)
            .apply()
    }

    fun verifyPin(pin: String): PinVerifyResult {
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        if (now < lockoutUntil) {
            return PinVerifyResult.LockedOut(remainingSeconds = ((lockoutUntil - now) / 1000L).toInt() + 1)
        }
        val stored = getDecrypted(KEY_PIN_HASH) ?: return PinVerifyResult.Invalid(0, MAX_ATTEMPTS)
        val parts = stored.split(":")
        if (parts.size != 2) return PinVerifyResult.Invalid(0, MAX_ATTEMPTS)
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expectedHash = Base64.decode(parts[1], Base64.NO_WRAP)
        val actualHash = hashPin(pin, salt)
        return if (MessageDigest.isEqual(expectedHash, actualHash)) {
            resetFailedPinAttempts()
            PinVerifyResult.Success
        } else {
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (attempts >= MAX_ATTEMPTS) {
                val until = now + LOCKOUT_DURATION_MS
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL, until)
                    .apply()
                PinVerifyResult.LockedOut(remainingSeconds = (LOCKOUT_DURATION_MS / 1000L).toInt())
            } else {
                prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts).apply()
                PinVerifyResult.Invalid(attempts, MAX_ATTEMPTS - attempts)
            }
        }
    }

    fun getLockoutRemainingSeconds(): Int {
        val remaining = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L) - System.currentTimeMillis()
        return if (remaining > 0L) (remaining / 1000L).toInt() + 1 else 0
    }

    fun resetFailedPinAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    private fun putEncrypted(key: String, value: String) {
        val enc = cipher.encrypt(value)
        prefs.edit().putString(key, enc).apply()
    }

    private fun getDecrypted(key: String): String? {
        val enc = prefs.getString(key, null) ?: return null
        return cipher.decrypt(enc)
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    companion object {
        private const val PREFS_NAME = "mobileterm_encrypted_vault"
        private const val KEY_PIN_HASH = "app_pin_hash"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "pin_lockout_until"
        const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L

        /**
         * Passphrase-based AES-256-GCM encryption for optional encrypted session export.
         */
        fun encryptWithPassphrase(plaintext: String, passphrase: String): String {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val keySpec = PBEKeySpec(passphrase.toCharArray(), salt, 60_000, 256)
            val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            return listOf(
                Base64.encodeToString(salt, Base64.NO_WRAP),
                Base64.encodeToString(iv, Base64.NO_WRAP),
                Base64.encodeToString(ct, Base64.NO_WRAP)
            ).joinToString(".")
        }

        fun decryptWithPassphrase(payload: String, passphrase: String): String? {
            return runCatching {
                val parts = payload.split(".")
                if (parts.size != 3) return null
                val salt = Base64.decode(parts[0], Base64.NO_WRAP)
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val ct = Base64.decode(parts[2], Base64.NO_WRAP)
                val keySpec = PBEKeySpec(passphrase.toCharArray(), salt, 60_000, 256)
                val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            }.getOrNull()
        }
    }
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class Invalid(val attempts: Int, val remainingAttempts: Int) : PinVerifyResult
    data class LockedOut(val remainingSeconds: Int) : PinVerifyResult
}
