package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vault.docs.data.Folder
import com.vault.docs.data.VaultData
import com.vault.docs.data.isNote
import com.vault.docs.ui.theme.Apple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Subfolders as colour cards: "FOLDERS · n" with See all, a swipeable row whose next card peeks in at the edge,
 * and a grid of every one when See all is on.
 */
@Composable
fun SubfolderCards(nav: Nav, d: VaultData, subs: List<Folder>) {
    var all by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("FOLDERS · ${subs.size}", style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.secondaryLabel, modifier = Modifier.weight(1f))
        if (subs.size > 2) Text(if (all) "Show less" else "See all ›", style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.accent,
            modifier = Modifier.clickable { all = !all }.padding(4.dp))
    }
    if (all) Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        subs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { f -> FolderCard(d, f, Modifier.weight(1f)) { nav.go(Route.FolderR(f.id)) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        // ~1.6 cards per screen width, so the next one always peeks in.
        val w: Dp = ((LocalConfiguration.current.screenWidthDp - 32) / if (subs.size == 1) 1f else 1.6f).dp
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(subs, key = { it.id }) { f -> FolderCard(d, f, Modifier.width(w)) { nav.go(Route.FolderR(f.id)) } }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun FolderCard(d: VaultData, f: Folder, modifier: Modifier, onClick: () -> Unit) {
    val inside = d.docs.filter { it.folderId == f.id }.sortedByDescending { it.added }
    val n = d.count(f.id)
    val kids = d.children(f.id).size
    val sub = listOfNotNull(if (n == 1) "1 file" else "$n files", if (kids > 0) (if (kids == 1) "1 folder" else "$kids folders") else null,
        inside.firstOrNull()?.let { SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(it.added)) }).joinToString(" · ")
    Box(modifier.height(136.dp).clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(cardColor(f.color, .05f), cardColor(f.color, .35f)))).clickable(onClick = onClick)) {
        Icon(glyph(f.icon), null, tint = Color.White.copy(.13f), modifier = Modifier.align(Alignment.BottomEnd).offset(x = 22.dp, y = 26.dp).size(110.dp).rotate(-12f))
        Column(Modifier.padding(14.dp)) {
            Text(sub, color = Color.White.copy(.85f), style = Apple.type.caption1, maxLines = 1)
            Text(f.name, color = Color.White, style = Apple.type.headline, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.weight(1f))
            // Little white "papers" for the newest files.
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                inside.take(3).forEach { doc ->
                    Box(Modifier.size(34.dp, 40.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(.9f)), contentAlignment = Alignment.Center) {
                        Icon(if (doc.isNote) Icons.Rounded.StickyNote2 else docGlyph(doc), null, tint = cardColor(f.color, .2f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
