package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vault.docs.data.*
import com.vault.docs.ui.theme.Apple
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

fun daysLeft(d: Doc): Long? = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(d.expiry)) }.getOrNull()

/** "3 mo", "12 days", "Expired". Null when not due within 6 months. */
fun dueLabel(d: Doc): String? {
    val n = daysLeft(d) ?: return null
    return when { n < 0 -> "Expired"; n == 0L -> "Today"; n < 45 -> "$n day${if (n == 1L) "" else "s"}"; n <= 183 -> "${n / 30} mo"; else -> null }
}

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy")
fun fmtDate(iso: String): String? = runCatching { LocalDate.parse(iso).format(DATE) }.getOrNull()

fun expiryText(d: Doc): String? = fmtDate(d.expiry)?.let { if ((daysLeft(d) ?: 0) < 0) "Expired $it" else "Valid till $it" }

fun isPdf(d: Doc) = d.mime.contains("pdf")
fun docGlyph(d: Doc): ImageVector = if (d.kind == "card") Icons.Rounded.CreditCard else if (isPdf(d)) Icons.Rounded.PictureAsPdf else if (d.mime.startsWith("image/")) Icons.Rounded.Image else Icons.Rounded.Description
fun docSub(d: Doc) = if (d.kind == "card") listOfNotNull(d.card?.type, d.card?.network?.takeIf { it.isNotEmpty() }, d.number.filter { it.isDigit() }.takeLast(4).takeIf { it.isNotEmpty() }?.let { "•••• $it" }).joinToString(" · ") else expiryText(d) ?: d.number.takeIf { it.isNotBlank() }?.let(::mask) ?: listOf(if (isPdf(d)) "PDF" else if (d.mime.startsWith("image/")) "Image" else extOf(d.mime).uppercase(), fmtSize(d.size)).joinToString(" · ")

@Composable
fun vaultData(): VaultData = Vault.data.collectAsStateWithLifecycle().value

fun VaultData.folder(id: String) = folders.firstOrNull { it.id == id }
/** Documents in the folder and every subfolder under it. */
fun VaultData.count(id: String): Int = docs.count { it.folderId == id } + folders.filter { it.parent == id }.sumOf { count(it.id) }
val VaultData.topFolders get() = folders.filter { it.parent.isEmpty() || folders.none { f -> f.id == it.parent } }
fun VaultData.children(id: String) = folders.filter { it.parent == id }
/** "Work › Bosch › Payslips". */
fun VaultData.path(id: String): String = folder(id)?.let { f -> if (f.parent.isEmpty() || folder(f.parent) == null) f.name else path(f.parent) + " › " + f.name } ?: ""
/** The folder and everything below it. */
fun VaultData.subtree(id: String): Set<String> = setOf(id) + children(id).flatMap { subtree(it.id) }
fun plural(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

// ---------------- Wallet ----------------

@Composable
fun WalletScreen(nav: Nav) {
    val d = vaultData()
    val cards = d.docs.filter { it.onWallet }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Spacer(Modifier.height(28.dp))
        LargeTitle("Wallet", if (cards.isEmpty()) null else "${plural(cards.size, "card")} · tap to open")
        if (cards.isEmpty()) {
            Empty(Icons.Rounded.Style, "No cards yet", "Open a document and turn on Show on Wallet to keep it here.")
        } else WalletShuffle(nav, d, cards)
        Section("Folders")
        FolderTiles(d) { nav.go(Route.FolderR(it)) }
        BottomSpace()
    }
}

/** A solid card in a deeper shade of the folder's colour, with a soft sheen and the folder's icon as a watermark. */
@Composable
fun WalletCard(doc: Doc, folder: Folder?, modifier: Modifier = Modifier, full: Boolean = true, big: Boolean = false, strip: Boolean = false, onClick: () -> Unit = {}) {
    val base = folder?.color ?: 0xFF101114
    val due = dueLabel(doc)
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.fillMaxWidth().height(if (big) 200.dp else if (full) 172.dp else 114.dp)
            .shadow(if (big) 10.dp else 6.dp, shape, ambientColor = cardColor(base, .2f), spotColor = cardColor(base, .2f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(cardColor(base, .30f), cardColor(base, .55f))))
            .border(0.5.dp, Color.White.copy(.14f), shape)
            .clickable(onClick = onClick),
    ) {
        Icon(glyph(folder?.icon ?: "folder"), null, tint = Color.White.copy(.07f),
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 26.dp, y = 30.dp).size(150.dp).rotate(-12f))
        if (strip) Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(glyph(folder?.icon ?: "folder"), null, tint = Color.White.copy(.85f), modifier = Modifier.size(16.dp))
            Text(doc.name, color = Color.White, style = Apple.type.headline, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        } else Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(glyph(folder?.icon ?: "folder"), null, tint = Color.White.copy(.85f), modifier = Modifier.size(16.dp))
                Text((folder?.name ?: "Other").uppercase(), color = Color.White.copy(.7f), style = Apple.type.caption2.copy(fontWeight = FontWeight.SemiBold),
                    letterSpacing = 1.sp, modifier = Modifier.padding(start = 6.dp))
            }
            Text(doc.name, color = Color.White, style = Apple.type.title3, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        }
        if (due != null && !strip) Box(Modifier.align(Alignment.TopEnd).padding(18.dp)) { Pill(due, Color.White, Color(0xFFC93400)) }
        if (full || big) Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            if (doc.number.isNotBlank()) Text(if (big) doc.number else mask(doc.number), color = Color.White, style = Apple.type.headline.copy(fontWeight = FontWeight.Medium),
                letterSpacing = 2.sp)
            expiryText(doc)?.let { Text(it, color = Color.White.copy(.7f), style = Apple.type.footnote, modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}

@Composable
fun FolderTiles(d: VaultData, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        d.topFolders.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { f ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Apple.colors.cell).clickable { onOpen(f.id) }.padding(14.dp)) {
                        Sq(glyph(f.icon), Color(f.color), 32.dp)
                        Text(f.name, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.label, maxLines = 2, minLines = 2,
                            modifier = Modifier.padding(top = 12.dp))
                        Text(plural(d.count(f.id), "doc"), style = Apple.type.caption1, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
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
        // The hero: what needs doing, or a quiet all-clear.
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF101114)).clickable { nav.tab(Tab.Due) }.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (due.isEmpty()) Icons.Rounded.VerifiedUser else Icons.Rounded.EventRepeat, null, tint = if (due.isEmpty()) Color(0xFF30D158) else Color(0xFFFF9F0A), modifier = Modifier.size(18.dp))
                Text(if (due.isEmpty()) "All sealed" else "Needs attention", color = Color.White.copy(.85f), style = Apple.type.subheadline.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 8.dp))
            }
            Text(if (due.isEmpty()) plural(d.docs.size, "document") else plural(due.size, "renewal"), color = Color.White, style = Apple.type.figure, modifier = Modifier.padding(top = 14.dp))
            Text(if (due.isEmpty()) "Nothing expires in the next 6 months" else due.take(2).joinToString(" · ") { "${it.name}, ${dueLabel(it)}" },
                color = Color(0xFFA9AAB2), style = Apple.type.subheadline, maxLines = 1)
        }
        val soon = due.filter { (daysLeft(it) ?: 999) <= 60 }
        if (soon.isNotEmpty()) {
            Section("Expiring soon")
            Group { soon.take(3).forEachIndexed { i, doc ->
                Cell(doc.name, fmtDate(doc.expiry), icon = glyph(d.folder(doc.folderId)?.icon ?: ""), iconColor = Color(d.folder(doc.folderId)?.color ?: 0xFF8E8E93),
                    divider = i > 0, trail = { dueLabel(doc)?.let { Pill(it) } }) { nav.go(Route.DocR(doc.id)) }
            } }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Documents", "${d.docs.size}"); Stat("On Wallet", "${d.docs.count { it.onWallet }}"); Stat("Folders", "${d.folders.size}")
        }
        Section("Folders")
        Group {
            d.topFolders.forEachIndexed { i, f ->
                Cell(f.name, icon = glyph(f.icon), iconColor = Color(f.color), divider = i > 0, chevron = true,
                    trail = { Text("${d.count(f.id)}", color = Apple.colors.secondaryLabel, style = Apple.type.body) }) { nav.go(Route.FolderR(f.id)) }
            }
        }
        BottomSpace()
    }
}

@Composable
private fun RowScope.Stat(label: String, value: String) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Apple.colors.cell).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = Apple.type.footnote, color = Apple.colors.secondaryLabel)
        Text(value, style = Apple.type.title2, color = Apple.colors.label, modifier = Modifier.padding(top = 2.dp))
    }
}

// ---------------- Folder ----------------

@Composable
fun DocRow(doc: Doc, color: Color, divider: Boolean, sub: String = docSub(doc), onClick: () -> Unit) {
    if (doc.isNote) {
        Cell(noteTitle(doc), noteSub(doc), icon = Icons.Rounded.StickyNote2, iconColor = NoteYellow, tinted = true, divider = divider, chevron = true, onClick = onClick)
        return
    }
    val due = dueLabel(doc)
    val (state, p) = docSync(doc)
    val note = when (state) {
        DocSync.Up -> "Uploading ${(p * 100).toInt()}%"
        DocSync.Cloud -> "In Telegram"
        DocSync.Down -> "Downloading"
        DocSync.Wait -> "Waiting to upload"
        DocSync.Fail -> "Upload failed"
        else -> null
    }
    Cell(doc.name, listOfNotNull(sub, note, if (doc.note.isNotBlank()) "note" else null).joinToString(" · "), icon = docGlyph(doc), iconColor = color, tinted = true, divider = divider, chevron = false,
        titleColor = if (state == DocSync.Cloud) Apple.colors.secondaryLabel else Apple.colors.label,
        trail = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                due?.let { Pill(it); Spacer(Modifier.width(8.dp)) }
                SyncMark(state, p)
            }
        }, onClick = onClick)
}

@Composable
fun FolderScreen(nav: Nav, id: String) {
    val d = vaultData()
    val f = d.folder(id) ?: return LaunchedEffect(Unit) { nav.back() }
    val all = d.docs.filter { it.folderId == id }
    val notes = all.filter { it.isNote }.sortedByDescending { it.added }
    val docs = all.filter { !it.isNote }.sortedByDescending { it.added }
    val subs = d.children(id)
    Page({ TopBar(d.folder(f.parent)?.name ?: "Vault", { nav.back() }, "Edit") { nav.go(Route.EditFolder(id)) } }) {
        if (f.parent.isNotEmpty()) Text(d.path(f.parent) + " ›", style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.accent,
            modifier = Modifier.padding(start = 20.dp, bottom = 4.dp))
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Sq(glyph(f.icon), Color(f.color), 44.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(f.name, style = Apple.type.title1, color = Apple.colors.label)
                Text(listOfNotNull(if (subs.isNotEmpty()) plural(subs.size, "folder") else null, plural(docs.size, "document"), if (notes.isNotEmpty()) plural(notes.size, "note") else null, "encrypted").joinToString(" · "), style = Apple.type.subheadline, color = Apple.colors.secondaryLabel)
            }
        }
        Spacer(Modifier.height(18.dp))
        if (subs.isNotEmpty()) SubfolderCards(nav, d, subs)
        CloudOnlyStrip(docs)
        if (notes.isNotEmpty()) {
            Section("Notes")
            Group { notes.forEachIndexed { i, n -> DocRow(n, NoteYellow, i > 0) { nav.go(Route.NoteR(n.id)) } } }
            if (docs.isNotEmpty()) Section("Documents")
        }
        if (all.isEmpty() && subs.isEmpty()) Empty(glyph(f.icon), "Nothing here yet", "Tap + to add a PDF, photo or note to ${f.name}.")
        else if (docs.isNotEmpty()) Group { docs.forEachIndexed { i, doc -> DocRow(doc, Color(f.color), i > 0) { nav.go(Route.DocR(doc.id)) } } }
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
        Spacer(Modifier.height(28.dp))
        LargeTitle("Due", if (withExpiry.isEmpty()) null else "Soonest first")
        if (withExpiry.isEmpty()) Empty(Icons.Rounded.EventAvailable, "Nothing to renew", "Give a passport, licence or agreement an expiry date and it shows up here.")
        listOf("Within 6 months" to soon, "Later" to later).filter { it.second.isNotEmpty() }.forEach { (title, list) ->
            Section(title)
            Group {
                list.forEachIndexed { i, doc ->
                    DocRow(doc, Color(d.folder(doc.folderId)?.color ?: 0xFF8E8E93), i > 0, sub = expiryText(doc) ?: "") { nav.go(Route.DocR(doc.id)) }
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
        Spacer(Modifier.height(28.dp))
        LargeTitle("Settings")
        Section("Sync")
        SyncCell(nav)
        Section("Security")
        Group {
            if (Bio.available(act)) Cell("Fingerprint unlock", icon = Icons.Rounded.Fingerprint, iconColor = Color(0xFFFF2D55), divider = false, trail = {
                Toggle(bio) { on -> if (on) Bio.enable(act) { bio = it } else { Bio.disable(act); bio = false } }
            })
            Cell("Change vault password", icon = Icons.Rounded.Password, iconColor = Color(0xFF8E8E93), divider = Bio.available(act), chevron = true) { changing = true }
            Cell("New recovery key", if (Vault.hasRecovery) "Replaces your old key" else "Not set up yet", icon = Icons.Rounded.Key, iconColor = Color(0xFF1F8A3B), chevron = true) { nav.go(Route.Recovery) }
            var lockAfter by remember { mutableStateOf(com.vault.docs.AutoLock.seconds) }
            var lockMenu by remember { mutableStateOf(false) }
            Box {
                Cell("Auto-lock", icon = Icons.Rounded.Timer, iconColor = Color(0xFFFF9500), trail = {
                    Text(com.vault.docs.AutoLock.CHOICES.first { it.first == lockAfter }.second, color = Apple.colors.secondaryLabel, style = Apple.type.body)
                }) { lockMenu = true }
                androidx.compose.material3.DropdownMenu(lockMenu, { lockMenu = false }, Modifier.align(Alignment.CenterEnd)) {
                    com.vault.docs.AutoLock.CHOICES.forEach { (s, label) ->
                        androidx.compose.material3.DropdownMenuItem({ Text(label) }, { com.vault.docs.AutoLock.seconds = s; lockAfter = s; lockMenu = false })
                    }
                }
            }
            Cell("Lock now", icon = Icons.Rounded.Lock, iconColor = Color(0xFF101114)) { Vault.lock() }
        }
        Footnote("Vault locks when you leave it or the screen turns off. Screenshots and the preview in recent apps are blocked.")
        Section("Folders")
        Group { Cell("Edit folders", "Add, rename, reorder or delete", icon = Icons.Rounded.Folder, iconColor = Color(0xFF007AFF), divider = false, chevron = true) { nav.go(Route.Folders) } }
        Section("About")
        Group {
            val v = remember { runCatching { act.packageManager.getPackageInfo(act.packageName, 0).versionName }.getOrNull() ?: "" }
            Cell("Version", icon = Icons.Rounded.Info, iconColor = Color(0xFF8E8E93), divider = false, trail = { Text(v, style = Apple.type.body, color = Apple.colors.secondaryLabel) })
            Cell("Check for updates", icon = Icons.Rounded.SystemUpdate, iconColor = Color(0xFF1F8A3B), chevron = true) { com.vault.docs.AutoLock.away(); com.vault.docs.appdrop.AppDropUpdater.check(act, force = true) }
            Cell("Send feedback", icon = Icons.Rounded.Feedback, iconColor = Color(0xFF007AFF), chevron = true) { com.vault.docs.AutoLock.away(); com.vault.docs.appdrop.AppDropUpdater.openFeedback(act) }
        }
        BottomSpace()
    }
    if (changing) ChangePasswordDialog { changing = false }
}
