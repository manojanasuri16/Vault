package com.vault.docs.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
private data class KeyFile(
    val salt: String, val iterations: Int, val wrapped: String,
    /** The same data key, wrapped by the recovery key instead of the password. Empty until one is made. */
    val rSalt: String = "", val rWrapped: String = "",
)

/**
 * The vault: the sealed index (folders + document records) and the sealed files in [BlobStore].
 * Locked = no key in memory. Every change writes the index straight away.
 */
object Vault {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var dir: File
    private lateinit var store: BlobStore
    private var key: ByteArray? = null

    private val _data = MutableStateFlow(VaultData())
    val data: StateFlow<VaultData> = _data
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = ctx.filesDir
        store = LocalBlobStore(File(dir, "blobs"))
    }

    private val keyFile get() = File(dir, "key.json")
    private val indexFile get() = File(dir, "index.bin")
    val isSetUp get() = keyFile.exists()

    fun create(password: CharArray) {
        val dataKey = Crypto.random(32)
        writeKeyFile(password, dataKey)
        key = dataKey
        _data.value = VaultData()
        saveIndex()
        _unlocked.value = true
    }

    private fun readKeyFile(): KeyFile? = runCatching { json.decodeFromString(KeyFile.serializer(), keyFile.readText()) }.getOrNull()

    private fun writeKeyFile(password: CharArray, dataKey: ByteArray) {
        val salt = Crypto.random(16)
        val kek = Crypto.deriveKey(password, salt)
        val old = readKeyFile()
        val kf = KeyFile(b64(salt), Crypto.ITERATIONS, b64(Crypto.seal(kek, dataKey)), old?.rSalt ?: "", old?.rWrapped ?: "")
        writeKf(kf)
    }

    private fun writeKf(kf: KeyFile) {
        val tmp = File(dir, "key.json.tmp"); tmp.writeText(json.encodeToString(KeyFile.serializer(), kf)); tmp.renameTo(keyFile)
    }

    /** False when the password is wrong. Slow (key derivation): call off the main thread. */
    fun unlock(password: CharArray): Boolean {
        val kf = json.decodeFromString(KeyFile.serializer(), keyFile.readText())
        val kek = Crypto.deriveKey(password, unb64(kf.salt), kf.iterations)
        val dataKey = runCatching { Crypto.open(kek, unb64(kf.wrapped)) }.getOrNull() ?: return false
        key = dataKey
        _data.value = if (indexFile.exists()) json.decodeFromString(VaultData.serializer(), String(Crypto.open(dataKey, indexFile.readBytes()))) else VaultData()
        _unlocked.value = true
        return true
    }

    /** Unlock with a data key recovered some other way (fingerprint). False if it doesn't open the index. */
    fun unlockWithKey(dataKey: ByteArray): Boolean {
        val d = runCatching { if (indexFile.exists()) json.decodeFromString(VaultData.serializer(), String(Crypto.open(dataKey, indexFile.readBytes()))) else VaultData() }.getOrNull() ?: return false
        key = dataKey; _data.value = d; _unlocked.value = true
        return true
    }

    // ---- recovery key ----
    val hasRecovery get() = readKeyFile()?.rWrapped?.isNotEmpty() == true

    /** Makes a new recovery key (replacing any old one) and returns it, formatted XXXX-XXXX-… */
    fun newRecoveryKey(): String {
        val k = key ?: error("locked")
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"   // no 0/O, 1/I
        val raw = Crypto.random(24).map { alphabet[(it.toInt() and 0xFF) % 32] }.joinToString("")
        val salt = Crypto.random(16)
        val kf = readKeyFile() ?: error("no key file")
        writeKf(kf.copy(rSalt = b64(salt), rWrapped = b64(Crypto.seal(Crypto.deriveKey(raw.toCharArray(), salt), k))))
        onChange()
        return raw.chunked(4).joinToString("-")
    }

    /** Forgot password: open with the recovery key, then set [newPassword]. False if the key is wrong. */
    fun resetWithRecovery(recovery: String, newPassword: CharArray): Boolean {
        val kf = readKeyFile()?.takeIf { it.rWrapped.isNotEmpty() } ?: return false
        val clean = recovery.uppercase().filter { it.isLetterOrDigit() }
        val dk = runCatching { Crypto.open(Crypto.deriveKey(clean.toCharArray(), unb64(kf.rSalt)), unb64(kf.rWrapped)) }.getOrNull() ?: return false
        return resetWithKey(dk, newPassword)
    }

    /** Forgot password via a key recovered another way (fingerprint). */
    fun resetWithKey(dataKey: ByteArray, newPassword: CharArray): Boolean {
        if (!unlockWithKey(dataKey)) return false
        writeKeyFile(newPassword, dataKey)
        onChange()
        return true
    }

    /** The data key, for wrapping with the fingerprint key. Null when locked. */
    fun dataKey(): ByteArray? = key?.copyOf()

    fun changePassword(old: CharArray, new: CharArray): Boolean {
        val k = key ?: return false
        val kf = json.decodeFromString(KeyFile.serializer(), keyFile.readText())
        runCatching { Crypto.open(Crypto.deriveKey(old, unb64(kf.salt), kf.iterations), unb64(kf.wrapped)) }.getOrNull() ?: return false
        writeKeyFile(new, k)
        onChange()
        return true
    }

    fun lock() {
        _unlocked.value = false   // first, so sync never sees an emptied list while "unlocked"
        key?.fill(0); key = null
        _data.value = VaultData(emptyList(), emptyList())
    }

    private fun saveIndex() {
        val k = key ?: return
        val bytes = Crypto.seal(k, json.encodeToString(VaultData.serializer(), _data.value).toByteArray())
        val tmp = File(dir, "index.bin.tmp"); tmp.writeBytes(bytes); tmp.renameTo(indexFile)
    }

    /** Runs after every saved change (sync uses it). */
    var onChange: () -> Unit = {}

    private fun edit(f: (VaultData) -> VaultData) { _data.value = f(_data.value); saveIndex(); onChange() }

    // ---- for sync: only sealed bytes ----
    fun keyFileBytes(): ByteArray? = keyFile.takeIf { it.exists() }?.readBytes()
    fun indexBytes(): ByteArray? = indexFile.takeIf { it.exists() }?.readBytes()
    fun blobPath(blob: String): String? = store.path(blob)
    /** Bumps whenever a file lands on or leaves this phone, so the UI can redraw sync marks. */
    val localTick = MutableStateFlow(0)
    fun hasLocal(blob: String) = store.path(blob) != null

    /** A new phone restoring from Telegram: the password-wrapped key and the sealed index. Unlock with the password after. */
    fun installRestored(key: ByteArray, index: ByteArray?) {
        File(dir, "key.json.tmp").apply { writeBytes(key) }.renameTo(keyFile)
        if (index != null) File(dir, "index.bin.tmp").apply { writeBytes(index) }.renameTo(indexFile)
    }

    /** The document's bytes, from this phone or, failing that, [fetch] (Telegram). Cached here once fetched. */
    suspend fun load(doc: Doc, fetch: suspend (String) -> ByteArray?): ByteArray? {
        val k = key ?: return null
        store.get(doc.blob)?.let { return runCatching { Crypto.open(k, it) }.getOrNull() }
        val sealed = fetch(doc.blob) ?: return null
        store.put(doc.blob, sealed); localTick.value++
        return runCatching { Crypto.open(k, sealed) }.getOrNull()
    }

    // ---- folders ----
    fun saveFolder(folder: Folder) = edit { d ->
        if (d.folders.any { it.id == folder.id }) d.copy(folders = d.folders.map { if (it.id == folder.id) folder else it })
        else d.copy(folders = d.folders.filter { !it.fixed } + folder + d.folders.filter { it.fixed })
    }

    fun moveFolder(id: String, by: Int) = edit { d ->
        val l = d.folders.toMutableList(); val i = l.indexOfFirst { it.id == id }; val j = i + by
        if (i < 0 || j !in l.indices) d else { l.add(j, l.removeAt(i)); d.copy(folders = l) }
    }

    /** [moveTo] null deletes the folder's documents too. */
    fun deleteFolder(id: String, moveTo: String?) {
        val d = _data.value
        if (d.folders.firstOrNull { it.id == id }?.fixed != false) return
        if (moveTo == null) d.docs.filter { it.folderId == id }.forEach { x -> x.blobs().forEach(store::delete) }
        val up = d.folders.first { it.id == id }.parent
        edit {
            it.copy(
                // Its subfolders move up a level rather than vanish.
                folders = it.folders.filter { f -> f.id != id }.map { f -> if (f.parent == id) f.copy(parent = up) else f },
                docs = if (moveTo == null) it.docs.filter { x -> x.folderId != id } else it.docs.map { x -> if (x.folderId == id) x.copy(folderId = moveTo) else x },
            )
        }
    }

    // ---- documents ----
    fun addDoc(doc: Doc, bytes: ByteArray): Doc {
        val k = key ?: error("locked")
        val blob = "b" + UUID.randomUUID().toString().replace("-", "")
        store.put(blob, Crypto.seal(k, bytes))
        val d = doc.copy(id = newId(), blob = blob, size = bytes.size.toLong(), added = System.currentTimeMillis())
        edit { it.copy(docs = it.docs + d) }
        return d
    }

    /** A new empty note in [folderId]. */
    fun addNote(folderId: String): Doc {
        val d = Doc(id = newId(), folderId = folderId, name = "", kind = "note", added = System.currentTimeMillis())
        edit { it.copy(docs = it.docs + d) }
        return d
    }

    fun saveDoc(doc: Doc) = edit { d -> d.copy(docs = d.docs.map { if (it.id == doc.id) doc else it }) }

    fun deleteDoc(id: String) {
        _data.value.docs.firstOrNull { it.id == id }?.let { it.blobs().forEach(store::delete); localTick.value++ }
        edit { d -> d.copy(docs = d.docs.filter { it.id != id }) }
    }

    fun readDoc(doc: Doc): ByteArray? {
        val k = key ?: return null
        return store.get(doc.blob)?.let { runCatching { Crypto.open(k, it) }.getOrNull() }
    }

    /** Seals [bytes] into a new stored file and returns its key. */
    fun putBlob(bytes: ByteArray): String {
        val k = key ?: error("locked")
        val blob = "b" + UUID.randomUUID().toString().replace("-", "")
        store.put(blob, Crypto.seal(k, bytes)); localTick.value++
        return blob
    }
    fun dropBlob(blob: String) { store.delete(blob); localTick.value++ }

    /** Bank & cards › Cards, created when first needed. Returns its id. */
    fun cardsFolder(): String {
        val d = _data.value
        d.folders.firstOrNull { it.id == "cards" }?.let { return it.id }
        val parent = d.folders.firstOrNull { it.id == "bank" }?.id ?: ""
        saveFolder(Folder("cards", "Cards", 0xFF5856D6, "card", parent = parent))
        return "cards"
    }

    /** Cards still sitting directly in Bank & cards move into its Cards folder. */
    fun tidyCards() {
        if (_data.value.docs.none { it.kind == "card" && it.folderId == "bank" }) return
        val f = cardsFolder()
        edit { d -> d.copy(docs = d.docs.map { if (it.kind == "card" && it.folderId == "bank") it.copy(folderId = f) else it }) }
    }

    /** Adds or replaces a card. */
    fun saveCard(doc: Doc): Doc {
        val d = if (doc.id.isEmpty()) doc.copy(id = newId(), added = System.currentTimeMillis()) else doc
        edit { v -> if (v.docs.any { it.id == d.id }) v.copy(docs = v.docs.map { if (it.id == d.id) d else it }) else v.copy(docs = v.docs + d) }
        return d
    }

    fun newId() = UUID.randomUUID().toString().take(8)

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
