package com.vault.docs.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

/** Folder icons: stored by key so the look can change without touching saved data. */
val FOLDER_GLYPHS: LinkedHashMap<String, ImageVector> = linkedMapOf(
    "badge" to Icons.Rounded.Badge,
    "bank" to Icons.Rounded.AccountBalance,
    "card" to Icons.Rounded.CreditCard,
    "school" to Icons.Rounded.School,
    "work" to Icons.Rounded.Work,
    "loan" to Icons.Rounded.RequestQuote,
    "home" to Icons.Rounded.Home,
    "photo" to Icons.Rounded.PhotoLibrary,
    "folder" to Icons.Rounded.Folder,
    "car" to Icons.Rounded.DirectionsCar,
    "health" to Icons.Rounded.MedicalServices,
    "shield" to Icons.Rounded.Shield,
    "travel" to Icons.Rounded.Flight,
    "receipt" to Icons.AutoMirrored.Rounded.ReceiptLong,
    "gavel" to Icons.Rounded.Gavel,
    "phone" to Icons.Rounded.Smartphone,
    "key" to Icons.Rounded.Key,
    "family" to Icons.Rounded.FamilyRestroom,
    "savings" to Icons.Rounded.Savings,
    "star" to Icons.Rounded.Star,
)

/** v0.1.0 stored emoji; map them to keys. */
private val LEGACY = mapOf(
    "🪪" to "badge", "🏦" to "bank", "💳" to "card", "🎓" to "school", "💼" to "work", "📑" to "loan",
    "🏠" to "home", "🖼️" to "photo", "🗂️" to "folder", "🚗" to "car", "🩺" to "health", "🛡️" to "shield",
    "✈️" to "travel", "🧾" to "receipt", "📜" to "receipt", "⚖️" to "gavel", "📱" to "phone", "🔑" to "key",
    "👶" to "family", "💍" to "star",
)

fun glyphKey(icon: String): String = if (icon in FOLDER_GLYPHS) icon else LEGACY[icon] ?: "folder"
fun glyph(icon: String): ImageVector = FOLDER_GLYPHS[glyphKey(icon)]!!
