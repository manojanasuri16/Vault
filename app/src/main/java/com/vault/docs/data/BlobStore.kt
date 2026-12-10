package com.vault.docs.data

import java.io.File

/**
 * Where sealed file bytes live. Only ever sees encrypted data.
 * Today: [LocalBlobStore] on the phone. Next: a Telegram store (TDLib) that uploads to the user's private channel
 * and keeps a local cache, so the rest of the app doesn't change.
 */
interface BlobStore {
    fun put(key: String, sealed: ByteArray)
    fun get(key: String): ByteArray?
    fun delete(key: String)
    /** The file on this phone, if there is one (for uploading). */
    fun path(key: String): String? = null
}

class LocalBlobStore(private val dir: File) : BlobStore {
    init { dir.mkdirs() }
    private fun f(key: String) = File(dir, key.filter { it.isLetterOrDigit() || it == '_' })
    override fun put(key: String, sealed: ByteArray) {
        val tmp = File(dir, "$key.tmp"); tmp.writeBytes(sealed); tmp.renameTo(f(key))
    }
    override fun get(key: String): ByteArray? = f(key).takeIf { it.exists() }?.readBytes()
    override fun delete(key: String) { f(key).delete() }
    override fun path(key: String): String? = f(key).takeIf { it.exists() }?.path
}
