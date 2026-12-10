package com.vault.docs.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import com.vault.docs.data.Doc
import com.vault.docs.data.Folder
import com.vault.docs.data.Vault
import com.vault.docs.data.VaultData
import com.vault.docs.data.mask
import com.vault.docs.data.isCard
import com.vault.docs.shareDir
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val digits = { d: Doc -> d.number.filter { it.isDigit() } }
/** A payment card: 13-19 digits, or kept in a bank/card folder with a long number. */
private fun isPaymentCard(d: Doc, f: Folder?) = d.kind == "card" || digits(d).length in 13..19 && (f?.icon in setOf("bank", "card") || d.number.count { it.isDigit() } == d.number.count { !it.isWhitespace() })

private fun network(d: Doc): String? = (d.card?.network?.takeIf { it.isNotEmpty() } ?: detectNetwork(d.number)).takeIf { it.isNotEmpty() }

private fun d0(d: Doc) = d.card

@Composable
private fun NetworkMark(n: String) = when (n) {
    "Mastercard" -> Row {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFFEB001B)))
        Box(Modifier.offset(x = (-10).dp).size(26.dp).clip(CircleShape).background(Color(0xFFF79E1B).copy(.92f)))
    }
    "Visa" -> Text("VISA", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
    "American Express" -> Text("AMEX", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF2E77BB)).padding(horizontal = 5.dp, vertical = 2.dp))
    else -> Text(n, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, maxLines = 1)
}

private fun grouped(n: String) = n.filter { it.isDigit() }.chunked(4).joinToString("  ")
private fun maskedCard(n: String) = n.filter { it.isDigit() }.let { d -> d.dropLast(4).chunked(4).joinToString(" ") { "••••" } + " " + d.takeLast(4) }
private fun thru(d: Doc) = d.expiry.takeIf { it.length >= 7 }?.let { it.substring(5, 7) + "/" + it.substring(2, 4) }

/** A card drawn like the real thing: chip and network for bank cards, an emblem for IDs. */
@Composable
fun RealCard(doc: Doc, folder: Folder?, modifier: Modifier = Modifier, reveal: Boolean = false, compact: Boolean = false, color: Long? = null, top4: Boolean = false, onClick: (() -> Unit)? = null) {
    val base = color ?: folder?.color ?: 0xFF101114
    val pay = isPaymentCard(doc, folder)
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.fillMaxWidth().aspectRatio(1.586f).shadow(8.dp, shape, ambientColor = cardColor(base, .2f), spotColor = cardColor(base, .3f)).clip(shape)
            .background(Brush.linearGradient(listOf(cardColor(base, .05f), cardColor(base, .45f))))
            .border(0.5.dp, Color.White.copy(.16f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        // Sheen and watermark.
        Box(Modifier.size(220.dp).offset(x = 170.dp, y = (-90).dp).clip(CircleShape).background(Color.White.copy(.06f)))
        Icon(glyph(folder?.icon ?: "folder"), null, tint = Color.White.copy(.07f), modifier = Modifier.align(Alignment.BottomEnd).offset(x = 24.dp, y = 28.dp).size(140.dp).rotate(-12f))
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(glyph(folder?.icon ?: "folder"), null, tint = Color.White.copy(.85f), modifier = Modifier.size(15.dp))
                Text((d0(doc)?.type ?: folder?.name ?: "Other").uppercase(), color = Color.White.copy(.75f), style = Apple.type.caption2.copy(fontWeight = FontWeight.Bold),
                    letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 6.dp).weight(1f), maxLines = 1)
                if (top4 && doc.number.isNotBlank()) Text("•••• " + doc.number.filter { !it.isWhitespace() }.takeLast(4), color = Color.White.copy(.85f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                else dueLabel(doc)?.let { Pill(it, Color.White, Color(0xFFC93400)) }
            }
            Text(doc.name, color = Color.White, style = Apple.type.title3.copy(fontWeight = FontWeight.Bold), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            if (!compact) {
                Spacer(Modifier.weight(1f))
                if (pay) Box(Modifier.size(40.dp, 30.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Color(0xFFF5D98B), Color(0xFFC9A54A)))))
                Spacer(Modifier.height(10.dp))
                if (doc.number.isNotBlank()) Text(
                    when { reveal -> if (pay) grouped(doc.number) else doc.number; pay -> maskedCard(doc.number); else -> mask(doc.number) },
                    color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 18.sp, letterSpacing = 1.5.sp, maxLines = 1)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        d0(doc)?.holder?.takeIf { it.isNotBlank() }?.let { Text(it.uppercase(), color = Color.White.copy(.9f), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 1.2.sp, maxLines = 1) }
                        Text(if (pay) thru(doc)?.let { "VALID THRU  $it" } ?: "" else expiryText(doc) ?: "", color = Color.White.copy(.75f), style = Apple.type.caption1)
                    }
                    network(doc)?.takeIf { pay }?.let { NetworkMark(it) }
                }
            }
        }
    }
}

private const val PEEK = 72

/** Distinct card colours, picked by position so neighbours never match. */
val CARD_COLORS = listOf(0xFF2F6FD6, 0xFFE0603A, 0xFF2FA35A, 0xFF7A5AF0, 0xFFD6336C, 0xFF16808A, 0xFFB7791F, 0xFF364A7A)
fun walletColor(d: VaultData, doc: Doc): Long = doc.card?.color?.takeIf { it != 0L } ?: CARD_COLORS[d.docs.filter { it.onWallet }.indexOfFirst { it.id == doc.id }.coerceAtLeast(0) % CARD_COLORS.size]

/** The stack: every card's top edge (name and last 4), the last one in full. Tapping opens the sheet. */
@Composable
fun WalletShuffle(nav: Nav, d: VaultData, cards: List<Doc>) {
    var open by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        cards.forEachIndexed { i, doc ->
            val f = d.folder(doc.folderId)
            Box(Modifier.zIndex(i.toFloat()).then(if (i < cards.lastIndex) Modifier.height(PEEK.dp) else Modifier)) {
                RealCard(doc, f, Modifier.wrapContentHeight(Alignment.Top, unbounded = true), color = walletColor(d, doc), top4 = i < cards.lastIndex) { open = i }
            }
        }
    }
    open?.let { WalletSheet(nav, d, cards, it) { open = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletSheet(nav: Nav, d: VaultData, cards: List<Doc>, start: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(start) { cards.size }
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { reveal = false }
    val doc = cards[pager.currentPage]
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Apple.colors.groupedBackground) {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 24.dp), pageSpacing = 12.dp) { p ->
            RealCard(cards[p], d.folder(cards[p].folderId), color = walletColor(d, cards[p]), reveal = reveal && p == pager.currentPage) { if (cards[p].number.isNotBlank()) reveal = !reveal }
        }
        if (cards.size > 1) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(cards.size) { i ->
                Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(if (i == pager.currentPage) 16.dp else 6.dp).clip(CircleShape)
                    .background(if (i == pager.currentPage) Apple.colors.accent else Apple.colors.tertiaryLabel))
            }
        }
        Spacer(Modifier.height(14.dp))
        Group {
            var first = true
            fun div() = (!first).also { first = false }
            if (doc.number.isNotBlank()) Cell(if (reveal) doc.number else mask(doc.number), "Number · tap the card to ${if (reveal) "hide" else "show"}", divider = div(), trail = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (reveal) "Hide" else "Show", tint = Apple.colors.secondaryLabel,
                        modifier = Modifier.clip(CircleShape).clickable { reveal = !reveal }.padding(6.dp).size(20.dp))
                    Text("Copy", color = Apple.colors.accent, style = Apple.type.headline, modifier = Modifier.clickable { copySensitive(ctx, doc.name, doc.number) }.padding(6.dp))
                }
            })
            if (doc.isCard) {
                var cvv by remember(doc.id) { mutableStateOf(false) }
                doc.card?.holder?.takeIf { it.isNotBlank() }?.let { Cell(it, "Name on card", divider = div()) }
                Cell(cardThru(doc.expiry).ifEmpty { "Not set" }, "Valid thru", divider = div(), trail = dueLabel(doc)?.let { l -> { Pill(l) } })
                doc.card?.cvv?.takeIf { it.isNotBlank() }?.let { c ->
                    Cell(if (cvv) c else "•••", "CVV", divider = div(), trail = {
                        Text(if (cvv) "Hide" else "Show", color = Apple.colors.accent, style = Apple.type.headline, modifier = Modifier.clickable {
                            if (cvv) cvv = false else (ctx as? androidx.fragment.app.FragmentActivity)?.let { a -> com.vault.docs.data.Bio.confirm(a, "Show CVV") { cvv = true } }
                        }.padding(6.dp))
                    })
                }
            } else Cell(expiryText(doc) ?: "No expiry date", "Validity", divider = div(), trail = dueLabel(doc)?.let { l -> { Pill(l) } })
            Cell(d.path(doc.folderId).ifEmpty { "Other" }, "Folder", divider = div())
            if (doc.note.isNotBlank()) Cell(doc.note.lines().first(), "Note", divider = div())
        }
        Row(Modifier.padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val file = if (doc.isCard) doc.files.firstOrNull() else null
            if (!doc.isCard || file != null) {
                BigButton("View", Modifier.weight(1f), icon = Icons.Rounded.Fullscreen) { onClose(); nav.go(Route.ViewR(doc.id, if (file == null) -1 else if (doc.files.any { it.mime.startsWith("image/") }) -2 else 0)) }
                BigButton("Share", Modifier.weight(1f), filled = false, icon = Icons.Rounded.IosShare) {
                    scope.launch { share(ctx, if (file != null) doc.copy(blob = file.blob, mime = file.mime) else doc) }
                }
            }
            BigButton(if (doc.isCard) "Edit" else "Details", Modifier.weight(1f), filled = false, icon = Icons.Rounded.OpenInNew) { onClose(); nav.go(Route.DocR(doc.id)) }
        }
    }
}

private suspend fun share(ctx: Context, doc: Doc) {
    val bytes = withContext(Dispatchers.IO) { Vault.load(doc) { com.vault.docs.sync.Sync.fetch(it) } } ?: return
    val f = File(shareDir(ctx.cacheDir), doc.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "document" } + "." + extOf(doc.mime)).apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(ctx, "com.vault.docs.files", f)
    com.vault.docs.AutoLock.away()
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(doc.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share ${doc.name}"))
}
