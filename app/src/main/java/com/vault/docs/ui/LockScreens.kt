package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vault.docs.data.Vault
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SetupScreen() {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val err = when { p1.isNotEmpty() && p1.length < 8 -> "At least 8 characters"; p2.isNotEmpty() && p1 != p2 -> "Passwords don't match"; else -> null }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(top = 40.dp)) {
        LargeTitle("Vault password", "This locks every document. Write it down: if it's lost, your documents can't be opened.")
        Field(p1, { p1 = it }, "Password", password = true)
        Spacer(Modifier.height(10.dp))
        Field(p2, { p2 = it }, "Same password again", password = true)
        if (err != null) Text(err, color = Apple.colors.accent.copy(red = .8f), style = Apple.type.footnote, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
        Spacer(Modifier.height(24.dp))
        BigButton(if (busy) "Sealing…" else "Seal my vault", Modifier.padding(horizontal = 16.dp), enabled = !busy && err == null && p1.length >= 8 && p1 == p2) {
            busy = true
            scope.launch { withContext(Dispatchers.Default) { Vault.create(p1.toCharArray()) } }
        }
    }
}

@Composable
fun UnlockScreen(onBiometric: (() -> Unit)?) {
    var p by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { onBiometric?.invoke() }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).statusBarsPadding().imePadding().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Vault", style = Apple.type.figureLarge, color = Apple.colors.label)
        Text("Your documents, sealed.", style = Apple.type.subheadline, color = Apple.colors.secondaryLabel)
        Spacer(Modifier.height(48.dp))
        Field(p, { p = it; wrong = false }, "Vault password", password = true)
        if (wrong) Text("Wrong password", color = Apple.colors.accent.copy(red = .8f), style = Apple.type.footnote, modifier = Modifier.padding(8.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        BigButton(if (busy) "Unlocking…" else "Unlock", Modifier.padding(horizontal = 16.dp), enabled = !busy && p.isNotEmpty()) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { Vault.unlock(p.toCharArray()) }
                busy = false; if (!ok) wrong = true
            }
        }
        if (onBiometric != null) {
            Spacer(Modifier.height(10.dp))
            BigButton("Use fingerprint", Modifier.padding(horizontal = 16.dp), filled = false) { onBiometric() }
        }
    }
}
