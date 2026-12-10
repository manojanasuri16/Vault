package com.vault.docs.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.PersistableBundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.vault.docs.data.Doc
import com.vault.docs.data.Vault
import com.vault.docs.data.isNote
import com.vault.docs.shareDir
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** First page (PDF) or the image, decoded in memory only (PDF pages go through a temp file that's deleted at once). */
private fun preview(ctx: Context, doc: Doc, bytes: ByteArray): Pair<Bitmap?, Int> {
    if (!doc.mime.contains("pdf")) return if (!doc.mime.startsWith("image/")) null to 0 else BitmapFactory.decodeByteArray(bytes, 0, bytes.size) to 1
    val tmp = File(ctx.cacheDir, "pv_${doc.id}.pdf")
    return try {
        tmp.writeBytes(bytes)
        ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                r.openPage(0).use { p ->
                    val bmp = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp to r.pageCount
                }
            }
        }
    } catch (e: Exception) { null to 0 } finally { tmp.delete() }
}

private fun ext(doc: Doc) = extOf(doc.mime)
private fun fileName(doc: Doc) = doc.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "document" } + "." + ext(doc)

fun copySensitive(ctx: Context, label: String, text: String) {
    val clip = ClipData.newPlainText(label, text)
    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

@Composable
fun DocScreen(nav: Nav, id: String, act: FragmentActivity) {
    val d = vaultData()
    val doc = d.docs.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    if (doc.isNote) { NoteScreen(nav, id); return }
    if (doc.kind == "card") { CardEditScreen(nav, id, null, act); return }
    val folder = d.folders.firstOrNull { it.id == doc.folderId }
    var img by remember(doc.blob) { mutableStateOf<Bitmap?>(null) }
    var pages by remember(doc.blob) { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf(false) }
    // The file comes from this phone, or from Telegram the first time on a restored phone.
    var bytes by remember(doc.blob) { mutableStateOf<ByteArray?>(null) }
    var missing by remember(doc.blob) { mutableStateOf(false) }
    LaunchedEffect(doc.blob) {
        val b = withContext(Dispatchers.IO) { Vault.load(doc) { com.vault.docs.sync.Sync.fetch(it) } }
        if (b == null) { missing = true; return@LaunchedEffect }
        bytes = b
        withContext(Dispatchers.IO) { preview(act, doc, b) }.let { img = it.first; pages = it.second }
    }
    fun ready(): ByteArray? = bytes ?: null.also { Toast.makeText(act, if (missing) "This file isn't available" else "Still opening…", Toast.LENGTH_SHORT).show() }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(doc.mime.ifEmpty { "application/octet-stream" })) { uri ->
        if (uri != null) bytes?.let { b -> act.contentResolver.openOutputStream(uri)?.use { it.write(b) } }
    }
    Page({ TopBar(folder?.name ?: "Back", { nav.back() }, "Edit") { nav.go(Route.EditDoc(id, null, null)) } }) {
        LargeTitle(doc.name)
        if (doc.onWallet) Box(Modifier.padding(horizontal = 16.dp)) { RealCard(doc, folder, reveal = true, color = walletColor(d, doc)) }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().heightIn(min = 160.dp).clip(RoundedCornerShape(16.dp)).background(Apple.colors.cell)
            .clickable(enabled = bytes != null) { if (viewable(doc)) nav.go(Route.ViewR(doc.id)) else bytes?.let { openWith(act, doc, it) } }, contentAlignment = Alignment.Center) {
            img?.let { Image(it.asImageBitmap(), doc.name, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                ?: if (missing) Text("Not on this phone. Connect Telegram backup to download it.", color = Apple.colors.secondaryLabel, style = Apple.type.footnote, modifier = Modifier.padding(24.dp))
                else if (bytes == null) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = Apple.colors.secondaryLabel)
                else Text(if (viewable(doc)) "No preview" else "${extOf(doc.mime).uppercase()} file · tap to open", color = Apple.colors.secondaryLabel)
            if (pages > 1) Box(Modifier.align(Alignment.BottomEnd).padding(10.dp)) { Pill("$pages pages", Color.White, Color(0xFF101114)) }
        }
        NoteBox(doc) { nav.go(Route.NoteR(doc.id)) }
        Section("Details")
        Group {
            var first = true
            fun div() = (!first).also { first = false }
            if (doc.number.isNotBlank()) Cell(doc.number, "Number", divider = div(), trail = {
                Text("Copy", color = Apple.colors.accent, style = Apple.type.headline, modifier = Modifier.clickable { copySensitive(act, doc.name, doc.number) }.padding(6.dp))
            })
            expiryText(doc)?.let { Cell(it, "Expiry", divider = div(), trail = dueLabel(doc)?.let { l -> { Pill(l) } }) }
            Cell(folder?.name ?: "Other", "Folder", icon = glyph(folder?.icon ?: "folder"), iconColor = Color(folder?.color ?: 0xFF8E8E93), divider = div())
            Cell(listOf(if (doc.mime.contains("pdf")) "PDF" else if (doc.mime.startsWith("image/")) "Image" else extOf(doc.mime).uppercase(), fmtSize(doc.size)).joinToString(" · "), "File", divider = div())
            Cell("Show on Wallet", divider = div(), trail = { Toggle(doc.onWallet) { Vault.saveDoc(doc.copy(onWallet = it)) } })
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("Share", Modifier.weight(1f), icon = Icons.Rounded.IosShare) {
                val bytes = ready() ?: return@BigButton
                val f = File(shareDir(act.cacheDir), fileName(doc)).apply { writeBytes(bytes) }
                val uri = FileProvider.getUriForFile(act, "com.vault.docs.files", f)
                com.vault.docs.AutoLock.away()
                act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(doc.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share ${doc.name}"))
            }
            BigButton("Save copy", Modifier.weight(1f), filled = false, icon = Icons.Rounded.Download) { if (ready() != null) { com.vault.docs.AutoLock.away(); saver.launch(fileName(doc)) } }
        }
        Group { Cell("Delete document", icon = Icons.Rounded.Delete, iconColor = Red, titleColor = Red, divider = false) { deleting = true } }
        BottomSpace()
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete \"${doc.name}\"?") }, text = { Text("It's removed from the vault for good.") },
        confirmButton = { TextButton({ deleting = false; Vault.deleteDoc(doc.id); nav.back() }) { Text("Delete", color = Color(0xFFD70015)) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
    )
}

/** Add (from a picked file) or edit a document's details. Nothing is saved until Save. */
@Composable
fun EditDocScreen(nav: Nav, r: Route.EditDoc, act: FragmentActivity) {
    val d = vaultData()
    val old = r.id?.let { id -> d.docs.firstOrNull { it.id == id } }
    val picked = remember(r.uri) {
        r.uri?.let { uri ->
            val cr = act.contentResolver
            val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            Triple(name?.substringBeforeLast('.') ?: "", cr.getType(uri) ?: if (uri.path.orEmpty().endsWith(".pdf")) "application/pdf" else "", uri)
        }
    }
    var name by remember { mutableStateOf(old?.name ?: picked?.first ?: "") }
    var folderId by remember { mutableStateOf(old?.folderId ?: r.folderId ?: "other") }
    var number by remember { mutableStateOf(old?.number ?: "") }
    var expiry by remember { mutableStateOf(old?.expiry ?: "") }
    var onWallet by remember { mutableStateOf(old?.onWallet ?: false) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val expiryOk = expiry.isBlank() || runCatching { java.time.LocalDate.parse(expiry) }.isSuccess
    Page(ime = true, top = { TopBar("Cancel", { nav.back() }, if (busy) "Saving…" else "Save") {
            if (busy || name.isBlank() || !expiryOk) return@TopBar
            if (old != null) { Vault.saveDoc(old.copy(name = name.trim(), folderId = folderId, number = number.trim(), expiry = expiry.trim(), onWallet = onWallet)); nav.back(); return@TopBar }
            val p = picked ?: return@TopBar
            busy = true
            val bytes = act.contentResolver.openInputStream(p.third)?.use { it.readBytes() }
            if (bytes == null) { busy = false; Toast.makeText(act, "Couldn't read that file", Toast.LENGTH_SHORT).show(); return@TopBar }
            val doc = Vault.addDoc(Doc("", folderId, name.trim(), number.trim(), expiry.trim(), onWallet, p.second), bytes)
            nav.back(); nav.go(Route.DocR(doc.id))
        } }) {
        LargeTitle(if (old == null) "Add document" else "Edit details")
        Section("Name"); Field(name, { name = it }, "e.g. PAN card")
        Section("Number · optional"); Field(number, { number = it }, "PAN, Aadhaar, licence number…")
        Section("Expiry · optional")
        Group {
            Cell(fmtDate(expiry) ?: "No expiry date", icon = Icons.Rounded.Event, iconColor = Color(0xFFFF9500), divider = false,
                titleColor = if (expiry.isBlank()) Apple.colors.secondaryLabel else Apple.colors.label,
                trail = { if (expiry.isNotBlank()) Icon(Icons.Rounded.Close, "Clear", tint = Apple.colors.tertiaryLabel, modifier = Modifier.clip(CircleShape).clickable { expiry = "" }.padding(4.dp).size(20.dp)) }) { picking = true }
        }
        Footnote("Passports, licences, agreements and cards show up in Due before they expire.")
        Section("Folder")
        Group {
            d.folders.sortedBy { d.path(it.id).lowercase() }.forEachIndexed { i, f ->
                Cell(d.path(f.id), icon = glyph(f.icon), iconColor = Color(f.color), divider = i > 0,
                    trail = { if (f.id == folderId) Icon(Icons.Rounded.Check, null, tint = Apple.colors.accent, modifier = Modifier.size(22.dp)) }) { folderId = f.id }
            }
        }
        Section("Wallet")
        Group { Cell("Show as a card on Wallet", divider = false, trail = { Toggle(onWallet) { onWallet = it } }) }
        BottomSpace()
    }
    if (picking) ExpiryPicker(expiry, { expiry = it; picking = false }) { picking = false }
}

/** Material date picker, returning an ISO date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpiryPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val utc = java.time.ZoneOffset.UTC
    val start = runCatching { java.time.LocalDate.parse(current) }.getOrNull() ?: java.time.LocalDate.now().plusYears(1)
    val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(utc).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toString()) } }) { Text("Set") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DatePicker(state, showModeToggle = true) }
}

@Composable
fun ChangePasswordDialog(onDone: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDone, title = { Text("Change vault password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(old, { old = it }, "Current password", password = true)
                Field(new, { new = it }, "New password (8+ characters)", password = true)
                msg?.let { Text(it, color = Color(0xFFD70015)) }
            }
        },
        confirmButton = {
            TextButton({
                if (new.length < 8) msg = "At least 8 characters"
                else if (Vault.changePassword(old.toCharArray(), new.toCharArray())) onDone() else msg = "Current password is wrong"
            }) { Text("Change") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}
