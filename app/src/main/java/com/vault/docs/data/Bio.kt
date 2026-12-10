package com.vault.docs.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Fingerprint unlock: the vault's data key, wrapped by an Android Keystore key that only opens after a fingerprint.
 * Adding a new fingerprint to the phone invalidates it; the password still works.
 */
object Bio {
    private const val ALIAS = "vault_bio"
    private fun file(ctx: Context) = File(ctx.filesDir, "bio.bin")

    fun available(ctx: Context) = BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    fun enabled(ctx: Context) = file(ctx).exists()

    fun disable(ctx: Context) {
        file(ctx).delete()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun newKey(): SecretKey {
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).build())
        return g.generateKey()
    }

    private fun existingKey(): SecretKey? = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(ALIAS, null) as? SecretKey

    private fun prompt(act: FragmentActivity, title: String, cipher: Cipher, onOk: (Cipher) -> Unit, onFail: () -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText("Use password")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build()
        BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { r.cryptoObject?.cipher?.let(onOk) ?: onFail() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) = onFail()
        }).authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    /** A plain check (fingerprint or screen lock) before showing something secret, like a CVV. Without either, it just allows it. */
    fun confirm(act: FragmentActivity, title: String, onOk: () -> Unit) {
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(act).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) { onOk(); return }
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(auth).build()
        BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = onOk()
        }).authenticate(info)
    }

    /** Turn on: asks for a fingerprint, then stores the wrapped data key. */
    fun enable(act: FragmentActivity, done: (Boolean) -> Unit) {
        val dataKey = Vault.dataKey() ?: return done(false)
        val c = runCatching { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, newKey()) } }.getOrElse { return done(false) }
        prompt(act, "Turn on fingerprint unlock", c, { ok ->
            file(act).writeBytes(ok.iv + ok.doFinal(dataKey)); done(true)
        }, { done(false) })
    }

    fun unlock(act: FragmentActivity) {
        val bytes = file(act).takeIf { it.exists() }?.readBytes() ?: return
        val c = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, bytes, 0, 12)) }
        }.getOrElse { disable(act); return } // fingerprints changed: key is gone, fall back to password
        prompt(act, "Unlock Vault", c, { ok ->
            runCatching { ok.doFinal(bytes, 12, bytes.size - 12) }.getOrNull()?.let { Vault.unlockWithKey(it) }
        }, {})
    }

    /** Forgot password: the fingerprint gives back the data key, so a new password can be set. */
    fun recover(act: FragmentActivity, onKey: (ByteArray) -> Unit) {
        val bytes = file(act).takeIf { it.exists() }?.readBytes() ?: return
        val c = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, existingKey(), GCMParameterSpec(128, bytes, 0, 12)) }
        }.getOrElse { return }
        prompt(act, "Reset vault password", c, { ok -> runCatching { ok.doFinal(bytes, 12, bytes.size - 12) }.getOrNull()?.let(onKey) }, {})
    }
}
