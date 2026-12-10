package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vault.docs.data.*
import com.vault.docs.ui.theme.Apple
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun daysLeft(d: Doc): Long? = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(d.expiry)) }.getOrNull()

/** "3 mo", "12 d", "Expired". Null when not due within 6 months. */
fun dueLabel(d: Doc): String? {
    val n = daysLeft(d) ?: return null
    return when { n < 0 -> "Expired"; n < 45 -> "$n d"; n <= 183 -> "${n / 30} mo"; else -> null }
}

fun expiryText(d: Doc): String? = runCatching {
    val x = LocalDate.parse(d.expiry); if ((daysLeft(d) ?: 0) < 0) "Expired ${x.dayOfMonth} ${x.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${x.year}"
    else "Valid till ${x.dayOfMonth} ${x.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${x.year}"
}.getOrNull()

fun docSub(d: Doc) = expiryText(d) ?: d.number.takeIf { it.isNotBlank() }?.let(::mask) ?: listOf(if (d.mime.contains("pdf")) "PDF" else "Image", fmtSize(d.size)).joinToString(" · ")

@Composable
fun vaultData(): VaultData = Vault.data.collectAsStateWithLifecycle().value

// ---------------- Wallet ----------------

@Composable
fun WalletScreen(nav: Nav) {
    val d = vaultData()
    val cards = d.docs.filter { it.onWallet }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Spacer(Modifier.height(20.dp))
        LargeTitle("Wallet", if (cards.isEmpty()) "Pin your key IDs and cards here" else "${cards.size} card${if (cards.size == 1) "" else "s"} · tap to open")
        if (cards.isEmpty()) {
            Group { Cell("Open a document and turn on \"Show on Wallet\"", divider = false) }
        } else Column(Modifier.padding(horizontal = 16.dp)) {
            cards.forEachIndexed { i, doc ->
                val f = d.folders.firstOrNull { it.id == doc.folderId }
                WalletCard(doc, cardColor(f?.color ?: 0xFF101114), Modifier.offset(y = (-40 * i).dp), last = i == cards.lastIndex) { nav.go(Route.DocR(doc.id)) }
            }
            Spacer(Modifier.height((-40 * (cards.size - 1)).coerceAtMost(0).dp))
        }
        Section("Folders")
        FolderTiles(d) { nav.go(Route.FolderR(it)) }
        BottomSpace()
    }
}

@Composable
fun WalletCard(doc: Doc, color: Color, modifier: Modifier = Modifier, last: Boolean = true, big: Boolean = false, onClick: () -> Unit = {}) {
    val due = dueLabel(doc)
    Box(
        modifier.fillMaxWidth().height(if (big) 190.dp else if (last) 120.dp else 96.dp).shadow(6.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp)).background(color).clickable(onClick = onClick).padding(16.dp),
    ) {
        Column {
            Text(doc.name, color = Color.White, style = Apple.type.headline)
            if (doc.number.isNotBlank()) Text(if (big) doc.number else mask(doc.number), color = Color.White.copy(.8f), style = Apple.type.footnote, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        val tag = due ?: runCatching { LocalDate.parse(doc.expiry).year.toString() }.getOrNull()
        if (tag != null) Text(tag, color = Color.White, style = Apple.type.subheadline.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(10.dp)).background(if (due != null) Color(0xFFC93400) else Color.White.copy(.2f)).padding(horizontal = 10.dp, vertical = 5.dp))
        if ((last || big) && expiryText(doc) != null) Text(expiryText(doc)!!, color = Color.White.copy(.75f), style = Apple.type.footnote, modifier = Modifier.align(Alignment.BottomStart))
    }
}

@Composable
fun FolderTiles(d: VaultData, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        d.folders.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Apple.colors.cell).clickable { onOpen(f.id) }.padding(12.dp)) {
                        Sq(f.icon, Color(f.color), 28.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(f.name, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.label, maxLines = 2, minLines = 2)
                        Text("${d.docs.count { it.folderId == f.id }}", style = Apple.type.caption1, color = Apple.colors.secondaryLabel)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------------- Vault ----------------

@Composable
fun VaultScreen(nav: Nav) {
    val d = vaultData()
    val due = d.docs.filter { dueLabel(it) != null }.sortedBy { daysLeft(it) }
    Page({ TopBar(null, action = "Edit") { nav.go(Route.Folders) } }) {
        LargeTitle("Vault")
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF101114)).clickable { nav.tab(Tab.Due) }.padding(20.dp)) {
            Text(if (due.isEmpty()) "All sealed" else "Needs attention", color = Color.White, style = Apple.type.headline)
            Text(if (due.isEmpty()) "${d.docs.size} documents" else "${due.size} renewal${if (due.size > 1) "s" else ""}", color = Color.White, style = Apple.type.figure, modifier = Modifier.padding(top = 10.dp))
            Text(if (due.isEmpty()) "Nothing expiring in the next 6 months" else due.take(2).joinToString(" · ") { "${it.name} ${dueLabel(it)}" }, color = Color(0xFFB5B6BD), style = Apple.type.subheadline)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Documents", "${d.docs.size}"); Stat("On Wallet", "${d.docs.count { it.onWallet }}"); Stat("Folders", "${d.folders.size}")
        }
        Section("Folders")
        Group {
            d.folders.forEachIndexed { i, f ->
                Cell(f.name, icon = f.icon, iconColor = Color(f.color), divider = i > 0, chevron = true,
                    trail = { Text("${d.docs.count { it.folderId == f.id }}", color = Apple.colors.secondaryLabel, style = Apple.type.body) }) { nav.go(Route.FolderR(f.id)) }
            }
        }
        BottomSpace()
    }
}

@Composable
private fun RowScope.Stat(label: String, value: String) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Apple.colors.cell).padding(12.dp)) {
        Text(label, style = Apple.type.footnote, color = Apple.colors.secondaryLabel)
        Text(value, style = Apple.type.title3, color = Apple.colors.label)
    }
}

// ---------------- Folder ----------------

@Composable
fun FolderScreen(nav: Nav, id: String) {
    val d = vaultData()
    val f = d.folders.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    val docs = d.docs.filter { it.folderId == id }
    Page({ TopBar("Back", { nav.back() }, "Edit") { nav.go(Route.EditFolder(id)) } }) {
        LargeTitle(f.name, "${docs.size} document${if (docs.size == 1) "" else "s"} · all sealed")
        if (docs.isEmpty()) Group { Cell("No documents yet. Tap + to add one.", divider = false) }
        else Group {
            docs.forEachIndexed { i, doc ->
                Cell(doc.name, docSub(doc), icon = doc.name.take(1).uppercase(), iconColor = Color(f.color), divider = i > 0, chevron = dueLabel(doc) == null,
                    trail = dueLabel(doc)?.let { { Pill(it) } }) { nav.go(Route.DocR(doc.id)) }
            }
        }
        BottomSpace()
    }
}

// ---------------- Due ----------------

@Composable
fun DueScreen(nav: Nav) {
    val d = vaultData()
    val withExpiry = d.docs.filter { daysLeft(it) != null }.sortedBy { daysLeft(it) }
    val soon = withExpiry.filter { dueLabel(it) != null }
    val later = withExpiry - soon.toSet()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Spacer(Modifier.height(20.dp))
        LargeTitle("Due", "Anything with an expiry date shows here")
        if (withExpiry.isEmpty()) Group { Cell("Add an expiry date to a passport, licence or agreement to see it here.", divider = false) }
        listOf("Soon" to soon, "Later" to later).filter { it.second.isNotEmpty() }.forEach { (title, list) ->
            Section(title)
            Group {
                list.forEachIndexed { i, doc ->
                    val f = d.folders.firstOrNull { it.id == doc.folderId }
                    Cell(doc.name, expiryText(doc), icon = f?.icon ?: "🗂️", iconColor = Color(f?.color ?: 0xFF8E8E93), divider = i > 0,
                        trail = dueLabel(doc)?.let { { Pill(it) } }, chevron = dueLabel(doc) == null) { nav.go(Route.DocR(doc.id)) }
                }
            }
        }
        BottomSpace()
    }
}

// ---------------- Settings ----------------

@Composable
fun SettingsScreen(nav: Nav, act: FragmentActivity) {
    var bio by remember { mutableStateOf(Bio.enabled(act)) }
    var changing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Spacer(Modifier.height(20.dp))
        LargeTitle("Settings")
        Section("Security")
        Group {
            if (Bio.available(act)) Cell("Fingerprint unlock", divider = false, trail = {
                Toggle(bio) { on -> if (on) Bio.enable(act) { bio = it } else { Bio.disable(act); bio = false } }
            })
            Cell("Auto-lock", "After 1 minute in the background", divider = Bio.available(act))
            Cell("Screenshots", "Blocked")
            Cell("Change vault password", chevron = true) { changing = true }
            Cell("Lock now", titleColor = Apple.colors.accent) { Vault.lock() }
        }
        Section("Folders")
        Group { Cell("Edit folders", "Add, rename, reorder or delete", divider = false, chevron = true) { nav.go(Route.Folders) } }
        Section("Storage")
        Group { Cell("On this phone", "Telegram sync comes next", divider = false) }
        BottomSpace()
    }
    if (changing) ChangePasswordDialog { changing = false }
}
