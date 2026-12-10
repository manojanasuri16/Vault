package com.vault.docs.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.vault.docs.data.Attachment
import com.vault.docs.data.CardInfo
import com.vault.docs.data.Doc
import com.vault.docs.data.Vault
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.YearMonth

val CARD_TYPES = listOf("Credit", "Debit", "Prepaid", "Other")
val NETWORKS = listOf("Visa", "Mastercard", "RuPay", "American Express", "Diners Club", "Discover")
/** Card colours offered in the editor: black, forest, navy, wine, metal, sage, copper. */
val CARD_SWATCHES = listOf(0xFF2A2B30, 0xFF2E7D55, 0xFF3550B5, 0xFF9C3A66, 0xFFA7AAB2, 0xFF8DBB9A, 0xFFD08A3E)

/** Visa, Mastercard… from the first digits, or "" when unsure. */
fun detectNetwork(number: String): String {
    val n = number.filter { it.isDigit() }
    return when {
        n.startsWith("4") -> "Visa"
        n.take(2).toIntOrNull() in 51..55 || n.take(4).toIntOrNull() in 2221..2720 -> "Mastercard"
        n.startsWith("34") || n.startsWith("37") -> "American Express"
        n.startsWith("36") || n.startsWith("38") || n.take(3).toIntOrNull() in 300..305 -> "Diners Club"
        n.startsWith("60") || n.startsWith("65") || n.startsWith("81") || n.startsWith("82") || n.startsWith("508") -> "RuPay"
        else -> ""
    }
}

/** "2028-08-31" → "08/28". */
fun cardThru(expiry: String) = expiry.takeIf { it.length >= 7 }?.let { it.substring(5, 7) + "/" + it.substring(2, 4) } ?: ""

/** A file the editor holds: already stored ([blob]) or just picked ([bytes]). */
private data class Pending(val label: String, val mime: String, val blob: String = "", val bytes: ByteArray? = null, val size: Long = 0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEditScreen(nav: Nav, id: String?, folderId: String?, act: FragmentActivity) {
    val d = vaultData()
    val old = id?.let { i -> d.docs.firstOrNull { it.id == i } }
    val c0 = old?.card ?: CardInfo()
    var name by remember { mutableStateOf(old?.name ?: "") }
    var type by remember { mutableStateOf(c0.type) }
    var number by remember { mutableStateOf(TextFieldValue(old?.number ?: "")) }
    var holder by remember { mutableStateOf(c0.holder) }
    var thru by remember { mutableStateOf(TextFieldValue(cardThru(old?.expiry ?: ""))) }
    var cvv by remember { mutableStateOf(c0.cvv) }
    var network by remember { mutableStateOf(c0.network) }
    var networkSet by remember { mutableStateOf(c0.networkSet) }
    var color by remember { mutableLongStateOf(c0.color) }
    val files = remember { mutableStateListOf<Pending>().apply { old?.files?.forEach { add(Pending(it.label, it.mime, it.blob, size = it.size)) } } }
    val removed = remember { mutableStateListOf<String>() }
    var pickNet by remember { mutableStateOf(false) }
    var pickFiles by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var showCvv by remember { mutableStateOf(old == null) }

    val shownNet = if (networkSet) network else detectNetwork(number.text)
    val thruOk = thru.text.isEmpty() || Regex("""(0[1-9]|1[0-2])/\d\d""").matches(thru.text)
    val preview = Doc(old?.id ?: "", old?.folderId ?: folderId ?: "bank", name.ifBlank { "Card name" }, number.text, thruIso(thru.text), true, kind = "card",
        card = CardInfo(type, shownNet, networkSet, holder, cvv, color))
    val previewColor = if (color != 0L) color else old?.let { walletColor(d, it) } ?: CARD_COLORS[d.docs.count { it.onWallet } % CARD_COLORS.size]

    fun save() {
        if (!thruOk) { Toast.makeText(act, "Valid thru should look like 08/28", Toast.LENGTH_SHORT).show(); return }
        val stored = files.map { p -> if (p.bytes != null) Attachment(Vault.putBlob(p.bytes), p.mime, p.bytes.size.toLong(), p.label) else Attachment(p.blob, p.mime, p.size, p.label) }
        removed.forEach(Vault::dropBlob)
        Vault.saveCard((old ?: Doc("", folderId ?: "bank", "", onWallet = true, kind = "card")).copy(
            name = name.trim().ifEmpty { listOf(shownNet, type).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Card" } },
            number = number.text.trim(), expiry = thruIso(thru.text), files = stored,
            card = CardInfo(type, shownNet, networkSet, holder.trim(), cvv, color)))
        nav.back()
    }

    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Apple.colors.cell).clickable { nav.back() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, "Cancel", tint = Apple.colors.label, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(d.path(old?.folderId ?: folderId ?: "bank"), style = Apple.type.subheadline, color = Apple.colors.secondaryLabel)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(if (old == null) "New card" else "Card", style = Apple.type.largeTitle, color = Apple.colors.label, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
            // The card, tilted, updating as you type.
            Box(Modifier.padding(horizontal = 34.dp, vertical = 18.dp).graphicsLayer { rotationX = 12f; rotationY = -9f; rotationZ = 1.5f; cameraDistance = 14 * density }) {
                RealCard(preview, d.folder(preview.folderId), reveal = false, color = previewColor)
            }
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TileField("Card name", name, { name = it }, "e.g. HDFC Regalia", caps = KeyboardCapitalization.Words)
                Tile("Type") {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        CARD_TYPES.forEach { t ->
                            Text(t, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = if (t == type) Color.White else Apple.colors.secondaryLabel,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (t == type) Apple.colors.label else Apple.colors.fill).clickable { type = t }.padding(horizontal = 11.dp, vertical = 6.dp))
                        }
                    }
                }
                TileFieldV("Card number", number, { v ->
                    val digits = v.text.filter { it.isDigit() }.take(19)
                    val f = digits.chunked(4).joinToString(" ")
                    number = TextFieldValue(f, TextRange(f.length))
                }, "1234 5678 9012 3456", KeyboardType.Number, mono = true)
                TileField("Name on card", holder, { holder = it.uppercase() }, "As printed", caps = KeyboardCapitalization.Characters)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TileFieldV("Valid thru", thru, { v ->
                        val dg = v.text.filter { it.isDigit() }.take(4)
                        val f = if (dg.length > 2) dg.take(2) + "/" + dg.drop(2) else dg
                        thru = TextFieldValue(f, TextRange(f.length))
                    }, "MM/YY", KeyboardType.Number, mono = true, error = !thruOk, modifier = Modifier.weight(1f))
                    TileField("CVV", cvv, { cvv = it.filter { c -> c.isDigit() }.take(4) }, "•••", KeyboardType.NumberPassword, mono = true, secret = !showCvv,
                        modifier = Modifier.weight(1f), trailing = {
                            Icon(if (showCvv) Icons.Rounded.VisibilityOff else Icons.Rounded.Lock, if (showCvv) "Hide" else "Show", tint = Apple.colors.secondaryLabel,
                                modifier = Modifier.size(16.dp).clickable { if (showCvv) showCvv = false else com.vault.docs.data.Bio.confirm(act, "Show CVV") { showCvv = true } })
                        })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("Network", Modifier.weight(1f), trailing = { if (!networkSet && shownNet.isNotEmpty()) Text("AUTO", style = Apple.type.caption2.copy(fontWeight = FontWeight.Bold), color = Apple.colors.accent) },
                        onClick = { pickNet = true }) {
                        Text((shownNet.ifEmpty { "Choose" }) + "  ›", style = Apple.type.headline, color = if (shownNet.isEmpty()) Apple.colors.tertiaryLabel else Apple.colors.label, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
                    }
                    Tile("Photos & PDF", Modifier.weight(1f), onClick = { pickFiles = true }) {
                        val f = files.any { it.label == "Front" }; val b = files.any { it.label == "Back" }; val p = files.any { it.label == "PDF" }
                        Text(listOfNotNull(if (f) "Front ✓" else null, if (b) "Back ✓" else null, if (p) "PDF ✓" else null).joinToString(" · ").ifEmpty { "+ Add" },
                            style = Apple.type.headline, color = Apple.colors.accent, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
                    }
                }
                Tile("Card colour") {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Apple.colors.fill).then(if (color == 0L) Modifier.border(2.dp, Apple.colors.label, CircleShape) else Modifier)
                            .clickable { color = 0L }, contentAlignment = Alignment.Center) { Text("A", style = Apple.type.caption1.copy(fontWeight = FontWeight.Bold), color = Apple.colors.secondaryLabel) }
                        CARD_SWATCHES.forEach { s ->
                            Box(Modifier.size(26.dp).then(if (s == color) Modifier.border(2.dp, Apple.colors.label, CircleShape) else Modifier).padding(3.dp).clip(CircleShape).background(Color(s)).clickable { color = s })
                        }
                    }
                }
                if (old != null) Text("Delete card", style = Apple.type.headline, color = Red, modifier = Modifier.padding(start = 6.dp, top = 10.dp).clickable { deleting = true }.padding(6.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(14.dp).navigationBarsPadding().fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(Apple.colors.label).clickable { save() },
            contentAlignment = Alignment.Center) { Text(if (old == null) "Save card" else "Save changes", style = Apple.type.headline, color = Apple.colors.groupedBackground) }
    }

    if (pickNet) ModalBottomSheet({ pickNet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Apple.colors.groupedBackground) {
        val guess = detectNetwork(number.text)
        Text("Network", style = Apple.type.title2, color = Apple.colors.label, modifier = Modifier.padding(horizontal = 20.dp))
        Text(if (guess.isNotEmpty()) "Detected $guess from the first digits. Pick another if it's wrong." else "Pick the network printed on the card.",
            style = Apple.type.footnote, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp))
        var other by remember { mutableStateOf(if (networkSet && network !in NETWORKS) network else "") }
        Group {
            Cell("Detect automatically", guess.ifEmpty { "Not sure yet" }, icon = Icons.Rounded.AutoAwesome, iconColor = Apple.colors.accent,
                trail = { if (!networkSet) Icon(Icons.Rounded.Check, null, tint = Apple.colors.accent) }) { networkSet = false; network = ""; pickNet = false }
            NETWORKS.forEach { n ->
                Cell(n, if (n == guess) "Detected" else null, trail = { if (networkSet && network == n) Icon(Icons.Rounded.Check, null, tint = Apple.colors.accent) }) {
                    network = n; networkSet = true; pickNet = false
                }
            }
        }
        Section("Other")
        Field(other, { other = it }, "Type the network name")
        Box(Modifier.padding(16.dp).navigationBarsPadding()) {
            BigButton("Use this name", enabled = other.isNotBlank()) { network = other.trim(); networkSet = true; pickNet = false }
        }
    }

    if (pickFiles) FilesSheet(act, files, removed) { pickFiles = false }

    if (deleting && old != null) AlertDialog(
        onDismissRequest = { deleting = false }, title = { Text("Delete \"${old.name}\"?") }, text = { Text("The card and its photos are removed from the vault for good.") },
        confirmButton = { TextButton({ deleting = false; Vault.deleteDoc(old.id); nav.back() }) { Text("Delete", color = Red) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
}

private fun thruIso(t: String): String = Regex("""(0[1-9]|1[0-2])/(\d\d)""").matchEntire(t)?.let { m ->
    YearMonth.of(2000 + m.groupValues[2].toInt(), m.groupValues[1].toInt()).atEndOfMonth().toString()
} ?: ""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesSheet(act: FragmentActivity, files: MutableList<Pending>, removed: MutableList<String>, onClose: () -> Unit) {
    var target by remember { mutableStateOf(if (files.none { it.label == "Front" }) "Front" else "Back") }
    fun put(label: String, mime: String, bytes: ByteArray) {
        files.firstOrNull { it.label == label }?.let { old -> if (old.blob.isNotEmpty()) removed.add(old.blob); files.remove(old) }
        files.add(Pending(label, mime, bytes = bytes, size = bytes.size.toLong()))
        if (label == "Front" && files.none { it.label == "Back" }) target = "Back"
    }
    fun read(uri: Uri) = runCatching { act.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> u?.let(::read)?.let { put(target, act.contentResolver.getType(u) ?: "image/jpeg", it) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let(::read)?.let { put("PDF", "application/pdf", it) } }
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val page = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pages?.firstOrNull()?.imageUri
        page?.let(::read)?.let { put(target, "image/jpeg", it) }
    }
    fun scan() {
        val o = com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(false).setPageLimit(1)
            .setResultFormats(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(o).getStartScanIntent(act)
            .addOnSuccessListener { com.vault.docs.AutoLock.away(); scanner.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { Toast.makeText(act, "Scanner unavailable: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Apple.colors.groupedBackground) {
        Text("Photos & PDF", style = Apple.type.title2, color = Apple.colors.label, modifier = Modifier.padding(horizontal = 20.dp))
        Text("Optional. Kept encrypted with the card. Tap a slot, then scan or pick a photo.", style = Apple.type.footnote, color = Apple.colors.secondaryLabel,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Front", "Back").forEach { label ->
                Slot(label, files.firstOrNull { it.label == label }, label == target, Modifier.weight(1f), onPick = { target = label }) {
                    files.firstOrNull { it.label == label }?.let { p -> if (p.blob.isNotEmpty()) removed.add(p.blob); files.remove(p) }
                }
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(Icons.Rounded.DocumentScanner, "Scan card", Modifier.weight(1f)) { scan() }
            Action(Icons.Rounded.Image, "From gallery", Modifier.weight(1f)) { com.vault.docs.AutoLock.away(); gallery.launch("image/*") }
            Action(Icons.Rounded.PictureAsPdf, "Attach PDF", Modifier.weight(1f)) { com.vault.docs.AutoLock.away(); pdf.launch(arrayOf("application/pdf")) }
        }
        files.firstOrNull { it.label == "PDF" }?.let { p ->
            Group {
                Cell("PDF attached", fmtSize(p.size), icon = Icons.Rounded.PictureAsPdf, iconColor = Red, divider = false, trail = {
                    Text("Remove", color = Red, style = Apple.type.headline, modifier = Modifier.clickable { if (p.blob.isNotEmpty()) removed.add(p.blob); files.remove(p) }.padding(6.dp))
                })
            }
        }
        Box(Modifier.padding(16.dp).navigationBarsPadding()) { BigButton("Done") { onClose() } }
    }
}

@Composable
private fun Slot(label: String, p: Pending?, selected: Boolean, modifier: Modifier, onPick: () -> Unit, onRemove: () -> Unit) {
    var bmp by remember(p) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(p) {
        if (p == null || !p.mime.startsWith("image/")) return@LaunchedEffect
        val bytes = p.bytes ?: withContext(Dispatchers.IO) { Vault.load(Doc("", "", "", blob = p.blob)) { com.vault.docs.sync.Sync.fetch(it) } }
        bmp = bytes?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = 4 }) } }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.aspectRatio(1.586f).clip(shape).background(Apple.colors.cell)
        .border(if (selected) 2.dp else 1.dp, if (selected) Apple.colors.accent else Apple.colors.separator, shape).clickable(onClick = onPick), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (p == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Add, null, tint = Apple.colors.secondaryLabel); Text(label, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.secondaryLabel)
        } else {
            Text(label, style = Apple.type.caption1.copy(fontWeight = FontWeight.SemiBold), color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(.45f)).padding(horizontal = 6.dp, vertical = 2.dp))
            Icon(Icons.Rounded.Close, "Remove $label", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(.45f)).clickable(onClick = onRemove).padding(3.dp).size(14.dp))
        }
    }
}

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Apple.colors.cell).clickable(onClick = onClick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Apple.colors.accent, modifier = Modifier.size(22.dp))
        Text(text, style = Apple.type.caption1.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.label, modifier = Modifier.padding(top = 5.dp))
    }
}

/** A rounded bento tile with a small label on top. */
@Composable
private fun Tile(label: String, modifier: Modifier = Modifier, focused: Boolean = false, error: Boolean = false, trailing: (@Composable () -> Unit)? = null,
                 onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Apple.colors.cell)
        .then(if (focused || error) Modifier.border(2.dp, if (error) Red else Apple.colors.accent, shape) else Modifier)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = Apple.type.caption1, color = if (error) Red else Apple.colors.secondaryLabel, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun TileField(label: String, value: String, onChange: (String) -> Unit, placeholder: String, kb: KeyboardType = KeyboardType.Text, mono: Boolean = false,
                      secret: Boolean = false, caps: KeyboardCapitalization = KeyboardCapitalization.None, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    var tfv by remember { mutableStateOf(TextFieldValue(value)) }
    if (tfv.text != value) tfv = TextFieldValue(value, TextRange(value.length))
    TileFieldV(label, tfv, { tfv = it; onChange(it.text) }, placeholder, kb, mono, secret, caps, modifier = modifier, trailing = trailing)
}

@Composable
private fun TileFieldV(label: String, value: TextFieldValue, onChange: (TextFieldValue) -> Unit, placeholder: String, kb: KeyboardType = KeyboardType.Text, mono: Boolean = false,
                       secret: Boolean = false, caps: KeyboardCapitalization = KeyboardCapitalization.None, error: Boolean = false, modifier: Modifier = Modifier,
                       trailing: (@Composable () -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    Tile(label, modifier, focused, error, trailing) {
        Box(Modifier.padding(top = 5.dp)) {
            val style = Apple.type.headline.copy(color = Apple.colors.label, fontFamily = if (mono) FontFamily.Monospace else Apple.type.headline.fontFamily)
            if (value.text.isEmpty()) Text(placeholder, style = style.copy(color = Apple.colors.tertiaryLabel))
            BasicTextField(value, onChange, singleLine = true, textStyle = style, cursorBrush = SolidColor(Apple.colors.accent),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = kb),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused })
        }
    }
}
