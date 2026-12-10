package com.vault.docs.data

import kotlinx.serialization.Serializable

@Serializable
data class Folder(
    val id: String,
    val name: String,
    val color: Long,
    val icon: String,
    /** "Other" can't be deleted: documents always have somewhere to go. */
    val fixed: Boolean = false,
    /** Id of the folder this one sits in; empty for a top-level folder. */
    val parent: String = "",
)

@Serializable
data class Doc(
    val id: String,
    val folderId: String,
    val name: String,
    /** The ID number (PAN, Aadhaar, licence...). Shown masked, copyable. */
    val number: String = "",
    /** ISO date (yyyy-MM-dd) or empty. Drives the Due tab. */
    val expiry: String = "",
    val onWallet: Boolean = false,
    val mime: String = "",
    val size: Long = 0,
    val added: Long = 0,
    /** Key of the encrypted file in the blob store. Empty for notes. */
    val blob: String = "",
    /** Free text kept with the document (or the whole content of a note). Encrypted in the index. */
    val note: String = "",
    /** Extra files: a card's front and back photos and an optional PDF. */
    val files: List<Attachment> = emptyList(),
    /** Set for kind "card". */
    val card: CardInfo? = null,
    /** "file", "note" (text only) or "card" (a bank card, files optional). */
    val kind: String = "file",
)

@Serializable
data class VaultData(
    val folders: List<Folder> = defaultFolders(),
    val docs: List<Doc> = emptyList(),
)

fun defaultFolders() = listOf(
    Folder("ids", "IDs", 0xFF007AFF, "badge"),
    Folder("bank", "Bank & cards", 0xFF34C759, "bank"),
    Folder("edu", "Education", 0xFFFF9500, "school"),
    Folder("work", "Work", 0xFF30B0C7, "work"),
    Folder("other", "Other", 0xFF8E8E93, "folder", fixed = true),
)

val FOLDER_COLORS = listOf(
    0xFF007AFF, 0xFF34C759, 0xFF5856D6, 0xFFFF9500, 0xFF30B0C7,
    0xFFFF2D55, 0xFFA2845E, 0xFFAF52DE, 0xFF8E8E93, 0xFF101114, 0xFFC93400, 0xFF1F7A5A,
)

/** Shows only the last 4 characters: "•••• 4821". */
fun mask(n: String): String = if (n.length <= 4) n else "•••• " + n.takeLast(4)

val Doc.isNote get() = kind == "note"
val Doc.isCard get() = kind == "card"
/** Every stored file this item owns. */
fun Doc.blobs(): List<String> = listOfNotNull(blob.takeIf { it.isNotEmpty() }) + files.map { it.blob }

@Serializable
data class Attachment(val blob: String, val mime: String, val size: Long = 0, val label: String = "")

@Serializable
data class CardInfo(
    val type: String = "Credit",
    val network: String = "",
    /** True once the user picked the network; otherwise it follows the number. */
    val networkSet: Boolean = false,
    val holder: String = "",
    val cvv: String = "",
    /** 0 = automatic colour. */
    val color: Long = 0,
)
