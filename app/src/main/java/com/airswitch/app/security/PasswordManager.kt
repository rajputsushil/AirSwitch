package com.airswitch.app.security

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.Locale

class PasswordManager(context: Context) {

    sealed class VerifyResult {
        data object Success : VerifyResult()
        data class Wrong(val remainingAttempts: Int) : VerifyResult()
        data class LockedOut(val remainingSeconds: Long) : VerifyResult()
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePassphrase(phrase: String) {
        val hashHex = hashPassphrase(phrase)
        prefs.edit()
            .putString(KEY_PASSPHRASE_HASH, hashHex)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            .apply()
    }

    fun hasPassphrase(): Boolean {
        return !prefs.getString(KEY_PASSPHRASE_HASH, null).isNullOrEmpty()
    }

    fun verifyPassphrase(spoken: String): VerifyResult {
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL_MS, 0L)

        if (lockoutUntil > 0L) {
            if (now < lockoutUntil) {
                val remainingMs = lockoutUntil - now
                val remainingSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                return VerifyResult.LockedOut(remainingSeconds)
            } else {
                resetLockout()
            }
        }

        val storedHashHex = prefs.getString(KEY_PASSPHRASE_HASH, null)
        if (storedHashHex.isNullOrEmpty()) {
            return VerifyResult.Wrong(MAX_FAILED_ATTEMPTS)
        }

        val storedHash = hexToBytes(storedHashHex)
        val candidateHash = sha256Bytes(normalize(spoken))

        return if (storedHash != null && MessageDigest.isEqual(storedHash, candidateHash)) {
            resetLockout()
            VerifyResult.Success
        } else {
            val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL_MS, now + LOCKOUT_DURATION_MS)
                    .apply()
                VerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
            } else {
                prefs.edit()
                    .putInt(KEY_FAILED_ATTEMPTS, attempts)
                    .apply()
                VerifyResult.Wrong(MAX_FAILED_ATTEMPTS - attempts)
            }
        }
    }

    fun resetLockout() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_MS, 0L)
            .apply()
    }

    private fun normalize(input: String): String {
        return input.trim().lowercase(Locale.ROOT)
    }

    private fun hashPassphrase(phrase: String): String {
        return bytesToHex(sha256Bytes(normalize(phrase)))
    }

    private fun sha256Bytes(input: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(input.toByteArray(Charsets.UTF_8))
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return try {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "airswitch_security_prefs"
        private const val KEY_PASSPHRASE_HASH = "passphrase_sha256"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_MS = "lockout_until_ms"

        private const val MAX_FAILED_ATTEMPTS = 3
        private const val LOCKOUT_DURATION_MS = 60_000L
    }
}
