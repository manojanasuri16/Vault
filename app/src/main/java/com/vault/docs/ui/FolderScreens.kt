package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
                Cell(f.name, if (f.fixed) "Always kept" else d.docs.count { it.folderId == f.id }.let { n -> "$n document${if (n == 1) "" else "s"}" }, icon = f.icon, iconColor = Color(f.color), divider = i > 0,
                    lead = {
                        Box(Modifier.padding(end = 10.dp).size(22.dp).clip(CircleShape).background(if (f.fixed) Color.Transparent else Color(0xFFFF3B30))
                            .clickable(enabled = !f.fixed) { deleting = f }, contentAlignment = Alignment.Center) { if (!f.fixed) Text("−", color = Color.White, fontSize = 16.sp) }
                    },
                    trail = {
                        Row {
                            Arrow("↑", i > 0) { Vault.moveFolder(f.id, -1) }
                            Arrow("↓", i < d.folders.lastIndex) { Vault.moveFolder(f.id, 1) }
                        }
                    }) { nav.go(Route.EditFolder(f.id)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Group { Cell("＋ New folder", titleColor = Apple.colors.accent, divider = false) { nav.go(Route.EditFolder(null)) } }
        BottomSpace()
    }
    deleting?.let { f -> DeleteFolderDialog(f, d) { deleting = null } }
}

@Composable
private fun Arrow(t: String, enabled: Boolean, onClick: () -> Unit) =
    Text(t, fontSize = 18.sp, color = if (enabled) Apple.colors.secondaryLabel else Apple.colors.tertiaryLabel.copy(.15f),
        modifier = Modifier.clip(CircleShape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp))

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
                if (choosing) d.folders.filter { it.id != f.id }.forEach { o ->
                    Text("${o.icon}  ${o.name}", style = Apple.type.body, modifier = Modifier.fillMaxWidth().clickable { Vault.deleteFolder(f.id, o.id); onDone() }.padding(vertical = 10.dp))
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
fun EditFolderScreen(nav: Nav, id: String?) {
    val d = vaultData()
    val old = id?.let { i -> d.folders.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var color by remember { mutableLongStateOf(old?.color ?: FOLDER_COLORS[0]) }
    var icon by remember { mutableStateOf(old?.icon ?: "🗂️") }
    var deleting by remember { mutableStateOf(false) }
    Page(ime = true, top = { TopBar("Cancel", { nav.back() }, "Save") {
            if (name.isBlank()) return@TopBar
            Vault.saveFolder(Folder(old?.id ?: Vault.newId(), name.trim(), color, icon, old?.fixed ?: false)); nav.back()
        } }) {
        LargeTitle(if (old == null) "New folder" else "Edit folder")
        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) { Sq(icon, Color(color), 64.dp) }
        Section("Name"); Field(name, { name = it }, "e.g. Vehicle, Insurance")
        Section("Colour")
        Grid(FOLDER_COLORS, 6) { c ->
            Box(Modifier.size(34.dp).then(if (c == color) Modifier.border(2.dp, Apple.colors.label, CircleShape) else Modifier).padding(3.dp)
                .clip(CircleShape).background(Color(c)).clickable { color = c })
        }
        Section("Icon")
        Grid(FOLDER_ICONS, 6) { e ->
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (e == icon) Apple.colors.fill else Color.Transparent).clickable { icon = e }, contentAlignment = Alignment.Center) {
                Text(e, fontSize = 20.sp)
            }
        }
        if (old != null && !old.fixed) {
            Spacer(Modifier.height(20.dp))
            Group { Cell("Delete folder", titleColor = Color(0xFFD70015), divider = false) { deleting = true } }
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
