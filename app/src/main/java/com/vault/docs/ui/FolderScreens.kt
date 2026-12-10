package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vault.docs.data.*
import com.vault.docs.ui.theme.Apple

/** Edit mode for the folder list: reorder with ↑ ↓, tap to edit, − to delete, + New folder. */
@Composable
fun FoldersScreen(nav: Nav) {
    val d = vaultData()
    var deleting by remember { mutableStateOf<Folder?>(null) }
    Page({ TopBar("Back", { nav.back() }, "Done") { nav.back() } }) {
        LargeTitle("Folders", "Tap to edit · arrows to reorder")
        Group {
            d.folders.forEachIndexed { i, f ->
                Cell(d.path(f.id), if (f.fixed) "Always kept" else d.docs.count { it.folderId == f.id }.let { n -> "$n document${if (n == 1) "" else "s"}" }, icon = glyph(f.icon), iconColor = Color(f.color), divider = i > 0,
                    lead = {
                        Box(Modifier.padding(end = 10.dp).size(26.dp).clip(CircleShape).clickable(enabled = !f.fixed) { deleting = f }, contentAlignment = Alignment.Center) {
                            if (!f.fixed) Icon(Icons.Rounded.RemoveCircle, "Delete", tint = Color(0xFFFF3B30), modifier = Modifier.size(24.dp))
                        }
                    },
                    trail = {
                        Row {
                            Arrow(Icons.Rounded.KeyboardArrowUp, i > 0) { Vault.moveFolder(f.id, -1) }
                            Arrow(Icons.Rounded.KeyboardArrowDown, i < d.folders.lastIndex) { Vault.moveFolder(f.id, 1) }
                        }
                    }) { nav.go(Route.EditFolder(f.id)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Group { Cell("New folder", icon = Icons.Rounded.CreateNewFolder, iconColor = Apple.colors.accent, titleColor = Apple.colors.accent, divider = false) { nav.go(Route.EditFolder(null)) } }
        BottomSpace()
    }
    deleting?.let { f -> DeleteFolderDialog(f, d) { deleting = null } }
}

@Composable
private fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) =
    Icon(icon, null, tint = if (enabled) Apple.colors.secondaryLabel else Apple.colors.tertiaryLabel.copy(.2f),
        modifier = Modifier.clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(6.dp).size(24.dp))

@Composable
fun DeleteFolderDialog(f: Folder, d: VaultData, onDone: () -> Unit) {
    val n = d.docs.count { it.folderId == f.id }
    var choosing by remember { mutableStateOf(false) }
    if (n == 0) return AlertDialog(
        onDismissRequest = onDone, title = { Text("Delete \"${f.name}\"?") }, text = { Text("It's empty.") },
        confirmButton = { TextButton({ Vault.deleteFolder(f.id, "other"); onDone() }) { Text("Delete", color = Color(0xFFD70015)) } },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
    AlertDialog(
        onDismissRequest = onDone, title = { Text("Delete \"${f.name}\"?") },
        text = {
            Column {
                Text("It has $n document${if (n > 1) "s" else ""}. What should happen to ${if (n > 1) "them" else "it"}?")
                if (choosing) d.folders.filter { it.id !in d.subtree(f.id) }.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickable { Vault.deleteFolder(f.id, o.id); onDone() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Sq(glyph(o.icon), Color(o.color), 28.dp); Text(d.path(o.id), style = Apple.type.body, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton({ Vault.deleteFolder(f.id, "other"); onDone() }) { Text("Move to Other") }
                if (!choosing) TextButton({ choosing = true }) { Text("Move to another folder…") }
                TextButton({ Vault.deleteFolder(f.id, null); onDone() }) { Text("Delete folder and documents", color = Color(0xFFD70015)) }
                TextButton(onDone) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun EditFolderScreen(nav: Nav, id: String?, parent: String = "") {
    val d = vaultData()
    val old = id?.let { i -> d.folders.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var color by remember { mutableLongStateOf(old?.color ?: FOLDER_COLORS[0]) }
    var icon by remember { mutableStateOf(glyphKey(old?.icon ?: "folder")) }
    var deleting by remember { mutableStateOf(false) }
    Page(ime = true, top = { TopBar("Cancel", { nav.back() }, "Save") {
            if (name.isBlank()) return@TopBar
            Vault.saveFolder(Folder(old?.id ?: Vault.newId(), name.trim(), color, icon, old?.fixed ?: false, old?.parent ?: parent)); nav.back()
        } }) {
        LargeTitle(if (old == null) "New folder" else "Edit folder", (old?.parent ?: parent).takeIf { it.isNotEmpty() }?.let { "Inside " + d.path(it) })
        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) { Sq(glyph(icon), Color(color), 72.dp) }
        Section("Name"); Field(name, { name = it }, "e.g. Vehicle, Insurance")
        Section("Colour")
        Grid(FOLDER_COLORS, 6) { c ->
            Box(Modifier.size(34.dp).then(if (c == color) Modifier.border(2.dp, Apple.colors.label, CircleShape) else Modifier).padding(3.dp)
                .clip(CircleShape).background(Color(c)).clickable { color = c })
        }
        Section("Icon")
        Grid(FOLDER_GLYPHS.keys.toList(), 5) { k ->
            val on = k == icon
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(if (on) Color(color) else Apple.colors.fill).clickable { icon = k }, contentAlignment = Alignment.Center) {
                Icon(glyph(k), null, tint = if (on) Color.White else Apple.colors.secondaryLabel, modifier = Modifier.size(24.dp))
            }
        }
        if (old != null && !old.fixed) {
            Spacer(Modifier.height(20.dp))
            Group { Cell("Delete folder", icon = Icons.Rounded.Delete, iconColor = Red, titleColor = Red, divider = false) { deleting = true } }
        }
        BottomSpace()
    }
    if (deleting && old != null) DeleteFolderDialog(old, d) { deleting = false; if (Vault.data.value.folders.none { it.id == old.id }) nav.back() }
}

@Composable
private fun <T> Grid(items: List<T>, cols: Int, cell: @Composable (T) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Apple.colors.cell).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { cell(it) } }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
