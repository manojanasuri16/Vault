package com.vault.docs.sync

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.vault.docs.BuildConfig
import com.vault.docs.data.Crypto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the Telegram login is. */
sealed interface TgState {
    /** This build has no api_id/api_hash. */
    data object NotConfigured : TgState
    data object Starting : TgState
    data object WaitPhone : TgState
    data class WaitCode(val phone: String) : TgState
    data class WaitPassword(val hint: String) : TgState
    data class Ready(val name: String, val phone: String) : TgState
    data class Unsupported(val what: String) : TgState
    data object LoggedOut : TgState
}

class TgError(val code: Int, message: String) : Exception(message)

/**
 * A thin coroutine wrapper over TDLib: the user's own Telegram account, logged in on this phone.
 * TDLib keeps its session in filesDir/tdlib, encrypted with a random key that Android Keystore protects.
 */
object Tg {
    private val prefs get() = app.getSharedPreferences("tg", Context.MODE_PRIVATE)
    /** Optional keys the user entered themselves; null means the ones built into the app. */
    val customId get() = prefs.getInt("api_id", 0).takeIf { it != 0 }
    private val apiId get() = customId ?: BuildConfig.TG_API_ID
    private val apiHash get() = prefs.getString("api_hash", null) ?: BuildConfig.TG_API_HASH
    val configured get() = apiId != 0 && apiHash.isNotEmpty()

    private val _state = MutableStateFlow<TgState>(TgState.NotConfigured)
    val state: StateFlow<TgState> = _state

    private var client: Client? = null
    @Volatile private var closed = CompletableDeferred<Unit>()
    private lateinit var app: Context
    private var lastPhone = ""

    /** Sent messages get a temporary id; the real one arrives in an update. */
    private val sending = ConcurrentHashMap<Long, CompletableDeferred<TdApi.Message>>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (configured && client == null) _state.value = TgState.LoggedOut
    }

    /** Switches to the user's own API keys (or back to built-in with nulls). Only before login: resets the session. */
    suspend fun useKeys(id: Int?, hash: String?) {
        reset { prefs.edit().apply { if (id == null || hash.isNullOrBlank()) clear() else putInt("api_id", id).putString("api_hash", hash.trim()) }.apply() }
    }

    /** Drops an unfinished login and starts again from the phone number. */
    suspend fun restart() = reset {}

    private suspend fun reset(between: () -> Unit) {
        client?.let { runCatching { call(TdApi.Close(), 10_000) }; withTimeoutOrNull(10_000) { state.first { it == TgState.LoggedOut } } }
        client = null
        File(app.filesDir, "tdlib").deleteRecursively()
        File(app.cacheDir, "tdlib").deleteRecursively()
        between()
        _state.value = if (configured) TgState.LoggedOut else TgState.NotConfigured
        start()
    }

    val hasSession get() = File(app.filesDir, "tdlib/db/td.binlog").exists() || File(app.filesDir, "tdlib/db").listFiles()?.isNotEmpty() == true

    /** Starts TDLib (idempotent). Login state then flows through [state]. */
    fun start() {
        if (!configured || client != null) return
        _state.value = TgState.Starting
        Client.execute(TdApi.SetLogVerbosityLevel(1))
        client = Client.create({ onUpdate(it) }, null, null)
    }

    private fun onUpdate(o: TdApi.Object) {
        when (o) {
            is TdApi.UpdateAuthorizationState -> onAuth(o.authorizationState)
            is TdApi.UpdateFile -> uploads[o.file.id]?.let { cb -> val e = o.file.expectedSize.takeIf { it > 0 } ?: o.file.size; if (e > 0) cb(o.file.remote.uploadedSize.toFloat() / e) }
            is TdApi.UpdateMessageSendSucceeded -> sending.remove(o.oldMessageId)?.complete(o.message)
            is TdApi.UpdateMessageSendFailed -> sending.remove(o.oldMessageId)?.completeExceptionally(TgError(o.error.code, o.error.message))
        }
    }

    private fun onAuth(s: TdApi.AuthorizationState) {
        when (s) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> client?.send(TdApi.SetTdlibParameters(
                false, File(app.filesDir, "tdlib/db").path, File(app.cacheDir, "tdlib").path, dbKey(),
                false, false, false, false,
                apiId, apiHash, "en", Build.MODEL, Build.VERSION.RELEASE, BuildConfig.VERSION_NAME,
            )) {}
            is TdApi.AuthorizationStateWaitPhoneNumber -> _state.value = TgState.WaitPhone
            is TdApi.AuthorizationStateWaitCode -> _state.value = TgState.WaitCode(lastPhone)
            is TdApi.AuthorizationStateWaitPassword -> _state.value = TgState.WaitPassword(s.passwordHint)
            is TdApi.AuthorizationStateReady -> client?.send(TdApi.GetMe()) { me ->
                _state.value = if (me is TdApi.User) TgState.Ready(listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" "), me.phoneNumber)
                else TgState.Ready("", "")
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> _state.value = TgState.Unsupported("Confirm this login from another Telegram app")
            is TdApi.AuthorizationStateWaitRegistration -> _state.value = TgState.Unsupported("This number has no Telegram account. Sign up in the Telegram app first.")
            is TdApi.AuthorizationStateWaitEmailAddress, is TdApi.AuthorizationStateWaitEmailCode ->
                _state.value = TgState.Unsupported("Telegram wants an email login. Log in once in the Telegram app, then try again.")
            is TdApi.AuthorizationStateClosed -> { client = null; _state.value = TgState.LoggedOut; closed.complete(Unit); closed = CompletableDeferred() }
            is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing -> Unit
        }
    }

    /** Sends a query and waits for its answer; TDLib errors become [TgError]. */
    suspend fun <T : TdApi.Object> call(q: TdApi.Function<T>, timeoutMs: Long = 60_000): T {
        val c = client ?: throw TgError(0, "Telegram isn't connected")
        val d = CompletableDeferred<TdApi.Object>()
        c.send(q) { d.complete(it) }
        val r = withTimeout(timeoutMs) { d.await() }
        if (r is TdApi.Error) throw TgError(r.code, r.message)
        @Suppress("UNCHECKED_CAST") return r as T
    }

    suspend fun sendPhone(phone: String) { lastPhone = phone; call(TdApi.SetAuthenticationPhoneNumber(phone, null)) }
    suspend fun sendCode(code: String) { call(TdApi.CheckAuthenticationCode(code)) }
    suspend fun sendPassword(pw: String) { call(TdApi.CheckAuthenticationPassword(pw)) }

    suspend fun logOut() {
        val c = closed
        runCatching { call(TdApi.LogOut()) }
        withTimeoutOrNull(15_000) { c.await() }   // wait for TDLib to close before wiping its files
        client = null
        File(app.filesDir, "tdlib").deleteRecursively()
        File(app.cacheDir, "tdlib").deleteRecursively()
        File(app.filesDir, "tg.key").delete()
        _state.value = TgState.LoggedOut
        start()   // fresh client, ready for the next login
    }

    /** Uploads a file as a document and waits until Telegram has it. Returns the final message. */
    /** File id -> progress callback for uploads in flight. */
    private val uploads = ConcurrentHashMap<Int, (Float) -> Unit>()

    suspend fun sendDocument(chatId: Long, path: String, caption: String, onProgress: (Float) -> Unit = {}): TdApi.Message {
        val content = TdApi.InputMessageDocument(TdApi.InputFileLocal(path), null, true, TdApi.FormattedText(caption, arrayOf()))
        val temp = call(TdApi.SendMessage(chatId, null, null, null, null, content))
        if (temp.sendingState == null) return temp
        val fid = (temp.content as? TdApi.MessageDocument)?.document?.document?.id
        if (fid != null) uploads[fid] = onProgress
        val d = CompletableDeferred<TdApi.Message>().also { sending[temp.id] = it }
        return try { withTimeout(30 * 60_000L) { d.await() } } finally { if (fid != null) uploads.remove(fid) }
    }

    /** Downloads a document message's file; returns its local path. */
    suspend fun download(msg: TdApi.Message): String {
        val doc = (msg.content as? TdApi.MessageDocument)?.document?.document ?: throw TgError(0, "Not a document")
        val f = call(TdApi.DownloadFile(doc.id, 1, 0, 0, true), timeoutMs = 30 * 60_000L)
        if (!f.local.isDownloadingCompleted) throw TgError(0, "Download didn't finish")
        return f.local.path
    }

    // ---- TDLib database key, wrapped by a Keystore key (no user auth: sync runs while the vault is unlocked) ----

    private fun dbKey(): ByteArray {
        val f = File(app.filesDir, "tg.key")
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val kek = (ks.getKey("vault_tg", null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("vault_tg", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        if (f.exists()) runCatching {
            val b = f.readBytes()
            return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)
        }
        // first run, or the Keystore key changed: start a fresh session
        File(app.filesDir, "tdlib").deleteRecursively()
        val key = Crypto.random(32)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, kek) }
        f.writeBytes(c.iv + c.doFinal(key))
        return key
    }
}
