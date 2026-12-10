package com.vault.docs.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vault.docs.data.Doc
import com.vault.docs.data.VaultData
import com.vault.docs.ui.theme.Apple

private val CardH = 172.dp
private val Peek = 58.dp
private val SmallH = 56.dp
private val SmallPeek = 46.dp
private val Gap = 12.dp

/** Balance-style: tap a card and it rises to the top with its details beneath; the rest tuck in below. */
@Composable
fun WalletShuffle(nav: Nav, d: VaultData, cards: List<Doc>) {
    var sel by rememberSaveable { mutableStateOf<String?>(null) }
    val selIdx = cards.indexOfFirst { it.id == sel }
    val picked = selIdx >= 0
    val others = cards.indices.filter { it != selIdx }
    val density = LocalDensity.current
    val ctx = LocalContext.current
    var detailsH by remember { mutableStateOf(0.dp) }
    fun <T> spec() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)
    val totalH = if (!picked) Peek * (cards.size - 1) + CardH
        else CardH + Gap + detailsH + Gap + (if (others.isEmpty()) 0.dp else SmallPeek * (others.size - 1) + SmallH)
    val boxH by animateDpAsState(totalH, spec(), label = "stackH")
    Box(Modifier.fillMaxWidth().height(boxH)) {
        cards.forEachIndexed { i, doc ->
            val isSel = i == selIdx
            val k = others.indexOf(i)
            val yT: Dp = when { !picked -> Peek * i; isSel -> 0.dp; else -> CardH + Gap + detailsH + Gap + SmallPeek * k }
            val y by animateDpAsState(yT, spec(), label = "y")
            val h by animateDpAsState(if (picked && !isSel) SmallH else CardH, spec(), label = "h")
            WalletCard(doc, d.folder(doc.folderId),
                Modifier.padding(horizontal = 16.dp).offset(y = y).height(h).zIndex(if (isSel) 50f else i.toFloat())
                    .then(if (isSel) Modifier.pointerInput(doc.id) {
                        var dy = 0f
                        detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 60f) sel = null }) { _, v -> dy += v }
                    } else Modifier),
                full = if (picked) isSel else i == cards.lastIndex, strip = picked && !isSel) { sel = if (isSel) null else doc.id }
        }
        if (picked) {
            val doc = cards[selIdx]
            Column(Modifier.offset(y = CardH + Gap).fillMaxWidth().zIndex(40f).onSizeChanged { with(density) { detailsH = it.height.toDp() } }) {
                Group {
                    var first = true
                    fun div() = (!first).also { first = false }
                    if (doc.number.isNotBlank()) Cell(doc.number, "Number", divider = div(), trail = {
                        Text("Copy", color = Apple.colors.accent, style = Apple.type.headline,
                            modifier = Modifier.clickable { copySensitive(ctx, doc.name, doc.number) }.padding(6.dp))
                    })
                    Cell(expiryText(doc) ?: "No expiry", "Validity", divider = div(), trail = dueLabel(doc)?.let { l -> { Pill(l) } })
                    if (doc.note.isNotBlank()) Cell(doc.note.lines().first(), "Note", divider = div())
                }
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("View", Modifier.weight(1f), icon = Icons.Rounded.Fullscreen) { nav.go(Route.ViewR(doc.id)) }
                    BigButton("Details", Modifier.weight(1f), filled = false, icon = Icons.Rounded.OpenInNew) { nav.go(Route.DocR(doc.id)) }
                }
            }
        }
    }
}

