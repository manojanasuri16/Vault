package com.vault.docs.sync

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import android.content.Context
import com.vault.docs.data.Vault
import com.vault.docs.data.blobs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.drinkless.tdlib.TdApi
import java.io.File
import java.security.MessageDigest

sealed interface SyncStatus {
    data object Off : SyncStatus
    data class Working(val what: String) : SyncStatus
    data class Done(val at: Long, val files: Int) : SyncStatus
    data class Failed(val why: String) : SyncStatus
}

@Serializable
private data class SyncState(
    val chatId: Long = 0,
    val blobs: Map<String, Long> = emptyMap(),
    val indexMsg: Long = 0, val indexHash: String = "",
    val keyMsg: Long = 0, val keyHash: String = "",
)

/**
 * Mirrors the vault into a private channel in the user's own Telegram. Only sealed bytes leave the phone:
 * one message per document file, plus the sealed index and the password-wrapped key file (each replaced when it changes).
 * Captions carry a unique word so the messages can be found again from a new phone.
 */
object Sync {
    const val TITLE = "Vault · documents"
    private const val DESC = "Encrypted backup made by the Vault app. Please don't post, edit or delete messages here."
    private const val TAG_INDEX = "vaultindexfile"
    private const val TAG_KEY = "vaultkeyfile"
    private const val TAG_BLOB = "vaultblob"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private lateinit var app: Context
    private var pending: Job? = null

    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Off)
    val status: StateFlow<SyncStatus> = _status

    private val stateFile get() = File(app.filesDir, "sync.json")
    private var st: SyncState
        get() = runCatching { json.decodeFromString(SyncState.serializer(), stateFile.readText()) }.getOrDefault(SyncState())
        set(v) { val t = File(app.filesDir, "sync.json.tmp"); t.writeText(json.encodeToString(SyncState.serializer(), v)); t.renameTo(stateFile); remote.value = v.blobs.keys }

    /** Blob keys known to be in the Telegram channel. */
    val remote = MutableStateFlow<Set<String>>(emptySet())
    /** Uploads in flight: blob key -> 0..1. */
    val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    /** Blob keys being downloaded by "Download all". */
    val downloading = MutableStateFlow<Set<String>>(emptySet())

    val enabled get() = ::app.isInitialized && stateFile.exists()
    /** Observable twin of [enabled], for the UI. */
    val on = MutableStateFlow(false)

    fun init(ctx: Context) {
        app = ctx.applicationContext
        Tg.init(app)
        on.value = enabled
        if (enabled) remote.value = st.blobs.keys
        if (enabled && Tg.configured) Tg.start()
        scope.launch { Tg.state.collect { if (it is TgState.Ready && enabled) schedule(0) } }
    }

    /** Turn sync on after logging in: remembers it, then runs. */
    fun enable() { if (!enabled) st = SyncState(); on.value = true; schedule(0) }

    suspend fun disable() {
        lock.withLock { stateFile.delete(); on.value = false; Tg.logOut(); _status.value = SyncStatus.Off }
    }

    /** Called after every vault change: waits a moment so a burst of edits makes one sync. */
    fun schedule(delayMs: Long = 3_000) {
        if (!enabled) return
        pending?.cancel()
        pending = scope.launch { delay(delayMs); runCatching { run() } }
    }

    private suspend fun run() = lock.withLock {
        if (Tg.state.value !is TgState.Ready || !Vault.unlocked.value) return@withLock
        // Snapshot the document list now: if the vault locks mid-sync, the live list empties.
        val docs = Vault.data.value.docs
        if (!Vault.unlocked.value) return@withLock
        try {
            _status.value = SyncStatus.Working("Connecting")
            val chat = channel()
            var s = st

            // 1. key file (password-wrapped data key)
            val key = Vault.keyFileBytes()
            if (key != null && sha(key) != s.keyHash) {
                _status.value = SyncStatus.Working("Saving key")
                val m = Tg.sendDocument(chat, temp("vault-key.bin", key), "Vault key $TAG_KEY")
                if (s.keyMsg != 0L) runCatching { Tg.call(TdApi.DeleteMessages(chat, longArrayOf(s.keyMsg), true)) }
                s = s.copy(keyMsg = m.id, keyHash = sha(key)); st = s
            }

            // 2. document files not yet on Telegram
            val want = docs.flatMap { it.blobs() }.toSet()
            val missing = want - s.blobs.keys
            var remote: Map<String, Long>? = null
            missing.forEachIndexed { i, b ->
                _status.value = SyncStatus.Working("Uploading ${i + 1} of ${missing.size}")
                val known = (remote ?: allBlobs(chat).also { remote = it })[b]
                val id = known ?: run {
                    val path = Vault.blobPath(b) ?: return@forEachIndexed
                    progress.value = progress.value + (b to 0f)
                    try { Tg.sendDocument(chat, path, "Vault file $TAG_BLOB $b") { p -> progress.value = progress.value + (b to p) }.id }
                    finally { progress.value = progress.value - b }
                }
                s = s.copy(blobs = s.blobs + (b to id)); st = s
            }

            // 3. the index, after the files it points to
            val index = Vault.indexBytes()
            if (index != null && sha(index) != s.indexHash) {
                _status.value = SyncStatus.Working("Saving index")
                val m = Tg.sendDocument(chat, temp("vault-index.bin", index), "Vault index $TAG_INDEX")
                if (s.indexMsg != 0L) runCatching { Tg.call(TdApi.DeleteMessages(chat, longArrayOf(s.indexMsg), true)) }
                s = s.copy(indexMsg = m.id, indexHash = sha(index)); st = s
            }

            // 4. files of deleted documents
            val gone = s.blobs.filterKeys { it !in want }
            if (gone.isNotEmpty() && Vault.unlocked.value) {
                runCatching { Tg.call(TdApi.DeleteMessages(chat, gone.values.toLongArray(), true)) }
                s = s.copy(blobs = s.blobs - gone.keys); st = s
            }
            _status.value = SyncStatus.Done(System.currentTimeMillis(), s.blobs.size)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _status.value = SyncStatus.Failed(e.message ?: "Sync failed")
        }
    }

    /** A document file that isn't on this phone (restored vault): download it from Telegram. */
    suspend fun fetch(blob: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        Tg.start()
        if (withTimeoutOrNull(30_000) { Tg.state.first { it is TgState.Ready } } == null) { android.util.Log.w("VaultSync", "fetch: Telegram not ready"); return@withContext null }
        runCatching {
            val chat = channel()
            val msg = st.blobs[blob]?.let { id -> runCatching { Tg.call(TdApi.GetMessage(chat, id)) }.getOrNull() } ?: find(chat, blob) ?: return@runCatching null
            File(Tg.download(msg)).readBytes()
        }.also { if (it.getOrNull() == null) android.util.Log.w("VaultSync", "fetch: no message for $blob") }.onFailure { android.util.Log.w("VaultSync", "fetch failed", it) }.getOrNull()
    }

    /** Downloads every listed document that's only in Telegram, one at a time. */
    fun downloadAll(docs: List<com.vault.docs.data.Doc>) {
        val todo = docs.filter { it.blob.isNotEmpty() && !Vault.hasLocal(it.blob) && it.blob !in downloading.value }
        if (todo.isEmpty()) return
        downloading.value = downloading.value + todo.map { it.blob }
        scope.launch {
            for (d in todo) {
                runCatching { Vault.load(d) { fetch(it) } }
                downloading.value = downloading.value - d.blob
            }
        }
    }

    /** New phone: finds the channel and brings back the key file and index. False if there's no backup. */
    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val chat = findChannel() ?: return@withLock false
            val key = search(chat, TAG_KEY).firstOrNull() ?: return@withLock false
            val index = search(chat, TAG_INDEX).firstOrNull()
            val keyBytes = File(Tg.download(key)).readBytes()
            val indexBytes = index?.let { File(Tg.download(it)).readBytes() }
            Vault.installRestored(keyBytes, indexBytes)
            st = SyncState(chatId = chat, blobs = allBlobs(chat), keyMsg = key.id, keyHash = sha(keyBytes), indexMsg = index?.id ?: 0, indexHash = indexBytes?.let(::sha) ?: "")
            on.value = true
            true
        }
    }

    // ---- channel ----

    private suspend fun channel(): Long {
        st.chatId.takeIf { it != 0L }?.let { id -> if (runCatching { Tg.call(TdApi.GetChat(id)) }.isSuccess) return id }
        val id = findChannel() ?: Tg.call(TdApi.CreateNewSupergroupChat(TITLE, false, true, DESC, null, 0, false)).id
        st = st.copy(chatId = id)
        return id
    }

    private suspend fun findChannel(): Long? {
        repeat(5) { if (runCatching { Tg.call(TdApi.LoadChats(TdApi.ChatListMain(), 200)) }.isFailure) return@repeat }
        val ids = Tg.call(TdApi.SearchChats(TITLE, 20)).chatIds
        return ids.firstOrNull { id ->
            val c = Tg.call(TdApi.GetChat(id))
            c.title == TITLE && search(id, TAG_KEY).isNotEmpty()
        }
    }

    private suspend fun search(chat: Long, word: String): List<TdApi.Message> =
        Tg.call(TdApi.SearchChatMessages(chat, null, word, null, 0, 0, 20, TdApi.SearchMessagesFilterDocument())).messages
            .filter { m -> (m.content as? TdApi.MessageDocument)?.caption?.text?.contains(word) == true }

    private suspend fun find(chat: Long, blob: String): TdApi.Message? {
        val all = allBlobs(chat)
        if (all.isNotEmpty()) st = st.copy(blobs = st.blobs + all)
        return all[blob]?.let { Tg.call(TdApi.GetMessage(chat, it)) }
    }

    /** Every blob message in the channel, by blob key (captions are "... vaultblob <key>"). Pages through all of them. */
    private suspend fun allBlobs(chat: Long): Map<String, Long> {
        val out = HashMap<String, Long>()
        var from = 0L
        while (true) {
            val page = Tg.call(TdApi.GetChatHistory(chat, from, 0, 100, false)).messages
            if (page.isEmpty()) break
            for (m in page) {
                val cap = (m.content as? TdApi.MessageDocument)?.caption?.text ?: continue
                val key = cap.substringAfter("$TAG_BLOB ", "").trim()
                if (key.isNotEmpty()) out.putIfAbsent(key, m.id)
            }
            if (page.last().id == from) break
            from = page.last().id
        }
        return out
    }

    private fun temp(name: String, bytes: ByteArray): String =
        File(File(app.cacheDir, "up").apply { mkdirs() }, name).apply { writeBytes(bytes) }.path

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
