package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.vault.docs.data.Doc
import com.vault.docs.data.Vault
import com.vault.docs.data.isNote
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

val NoteYellow = Color(0xFFFFB800)

/** Editor for a note, or for the note on a document. Saves as you type. */
@Composable
fun NoteScreen(nav: Nav, id: String) {
    val d = vaultData()
    val doc = d.docs.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    val folder = d.folders.firstOrNull { it.id == doc.folderId }
    var title by remember(id) { mutableStateOf(doc.name) }
    var body by remember(id) { mutableStateOf(doc.note) }
    var deleting by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (doc.isNote && doc.name.isEmpty() && doc.note.isEmpty()) runCatching { focus.requestFocus() } }
    LaunchedEffect(title, body) {
        delay(400)
        val cur = Vault.data.value.docs.firstOrNull { it.id == id } ?: return@LaunchedEffect
        if (cur.name != title || cur.note != body) Vault.saveDoc(cur.copy(name = if (cur.isNote) title else cur.name, note = body))
    }
    Page({ TopBar(if (doc.isNote) folder?.name ?: "Back" else doc.name, { nav.back() }, if (doc.isNote) "Delete" else null) { deleting = true } }, ime = true) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            if (doc.isNote) BasicTextField(title, { title = it }, textStyle = Apple.type.title1.copy(color = Apple.colors.label),
                cursorBrush = SolidColor(Apple.colors.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp), decorationBox = { inner ->
                    Box { if (title.isEmpty()) Text("Title", style = Apple.type.title1, color = Apple.colors.tertiaryLabel); inner() }
                })
            else Text("Note", style = Apple.type.title1, color = Apple.colors.label, modifier = Modifier.padding(top = 6.dp))
            Text("Encrypted · edited ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())}" + (folder?.let { " · in ${it.name}" } ?: ""),
                style = Apple.type.caption1, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            BasicTextField(body, { body = it }, textStyle = Apple.type.body.copy(color = Apple.colors.label),
                cursorBrush = SolidColor(Apple.colors.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp).focusRequester(focus), decorationBox = { inner ->
                    Box { if (body.isEmpty()) Text(if (doc.isNote) "Write anything…" else "Joining date, contacts, anything worth keeping with this document…", style = Apple.type.body, color = Apple.colors.tertiaryLabel); inner() }
                })
        }
        Spacer(Modifier.height(200.dp))
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete this note?") }, text = { Text("It's removed from the vault for good.") },
        confirmButton = { TextButton({ deleting = false; Vault.deleteDoc(id); nav.back() }) { Text("Delete", color = Red) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
    )
}

/** The yellow note box under a document's preview. Tap to edit; "Add a note" when empty. */
@Composable
fun NoteBox(doc: Doc, onEdit: () -> Unit) {
    Section("Note")
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(if (doc.note.isBlank()) Apple.colors.cell else Color(0xFFFFFBEA))
        .then(if (doc.note.isBlank()) Modifier else Modifier.border(1.dp, Color(0xFFF3E3A6), RoundedCornerShape(14.dp)))
        .clickable(onClick = onEdit).padding(14.dp)) {
        if (doc.note.isBlank()) Text("Add a note", color = Apple.colors.accent, style = Apple.type.body)
        else Text(doc.note, color = Color(0xFF3A3220), style = Apple.type.subheadline, maxLines = 8)
    }
}

fun noteTitle(d: Doc) = d.name.ifBlank { d.note.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "Untitled note" }
fun noteSub(d: Doc): String {
    val lines = d.note.lines().filter { it.isNotBlank() }
    val rest = if (d.name.isBlank()) lines.drop(1) else lines
    return rest.firstOrNull()?.take(80) ?: if (d.note.isBlank()) "Empty note" else "Note"
}
