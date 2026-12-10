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
    /** Key of the encrypted file in the blob store. */
    val blob: String = "",
)

@Serializable
data class VaultData(
    val folders: List<Folder> = defaultFolders(),
    val docs: List<Doc> = emptyList(),
)

fun defaultFolders() = listOf(
    Folder("ids", "Government IDs", 0xFF007AFF, "🪪"),
    Folder("bank", "Bank & passbooks", 0xFF34C759, "🏦"),
    Folder("cards", "Credit cards", 0xFF5856D6, "💳"),
    Folder("edu", "Education", 0xFFFF9500, "🎓"),
    Folder("epfo", "EPFO", 0xFF30B0C7, "💼"),
    Folder("loans", "Loans", 0xFFFF2D55, "📑"),
    Folder("rent", "Rent & property", 0xFFA2845E, "🏠"),
    Folder("photos", "Photos", 0xFFAF52DE, "🖼️"),
    Folder("other", "Other", 0xFF8E8E93, "🗂️", fixed = true),
)

val FOLDER_COLORS = listOf(
    0xFF007AFF, 0xFF34C759, 0xFF5856D6, 0xFFFF9500, 0xFF30B0C7,
    0xFFFF2D55, 0xFFA2845E, 0xFFAF52DE, 0xFF8E8E93, 0xFF101114, 0xFFC93400, 0xFF1F7A5A,
)
val FOLDER_ICONS = listOf(
    "🪪", "🏦", "💳", "🎓", "💼", "📑", "🏠", "🖼️", "🗂️", "🚗", "🩺", "🛡️",
    "✈️", "🧾", "📜", "⚖️", "📱", "🔑", "👶", "💍",
)

/** Shows only the last 4 characters: "•••• 4821". */
fun mask(n: String): String = if (n.length <= 4) n else "•••• " + n.takeLast(4)
