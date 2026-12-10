package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vault.docs.data.Folder
import com.vault.docs.data.VaultData
import com.vault.docs.ui.theme.Apple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Subfolders as a 3-column grid of folders with fanned papers and a count badge. Every folder visible, no swipe. */
@Composable
fun SubfolderCards(nav: Nav, d: VaultData, subs: List<Folder>) {
    Text("FOLDERS · ${subs.size}", style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.secondaryLabel,
        modifier = Modifier.padding(start = 32.dp, end = 20.dp, bottom = 10.dp))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        subs.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { f -> FolderIcon(d, f, Modifier.weight(1f)) { nav.go(Route.FolderR(f.id)) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun FolderIcon(d: VaultData, f: Folder, modifier: Modifier, onClick: () -> Unit) {
    val n = d.count(f.id)
    val last = d.docs.filter { it.folderId == f.id }.maxOfOrNull { it.added }
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp, 68.dp)) {
            val back = cardColor(f.color, .45f)
            // Back panel with its tab.
            Box(Modifier.offset(y = 0.dp).size(34.dp, 16.dp).clip(RoundedCornerShape(topStart = 7.dp, topEnd = 9.dp)).background(back))
            Box(Modifier.fillMaxSize().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(back))
            // Three fanned papers.
            listOf(-9f to -8, 0f to 0, 7f to 8).forEach { (deg, dx) ->
                Box(Modifier.align(Alignment.TopCenter).offset(x = dx.dp, y = 6.dp).rotate(deg).size(46.dp, 40.dp)
                    .shadow(1.dp, RoundedCornerShape(4.dp)).background(Color.White, RoundedCornerShape(4.dp)))
            }
            // Glossy front.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(listOf(lerp(Color(f.color), Color.White, .15f), cardColor(f.color, .08f)))))
            // Count badge.
            Text("$n", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = 2.dp)
                    .border(2.dp, Apple.colors.groupedBackground, RoundedCornerShape(50))
                    .background(Color(0xFF111111), RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 1.dp))
        }
        Text(f.name, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.label, maxLines = 1,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        if (last != null) Text(SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(last)),
            style = Apple.type.caption2, color = Apple.colors.secondaryLabel, maxLines = 1)
    }
}
