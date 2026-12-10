package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
fun SetupScreen(onRestore: (() -> Unit)?) {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val err = when { p1.isNotEmpty() && p1.length < 8 -> "At least 8 characters"; p2.isNotEmpty() && p1 != p2 -> "Passwords don't match"; else -> null }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(top = 40.dp)) {
        Box(Modifier.padding(start = 20.dp, bottom = 18.dp).size(64.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF101114)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Shield, null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        LargeTitle("Vault password", "This password encrypts every document. Use one you don't use anywhere else.")
        Field(p1, { p1 = it }, "Password", password = true, autofill = ContentType.NewPassword)
        Spacer(Modifier.height(10.dp))
        Field(p2, { p2 = it }, "Same password again", password = true, autofill = ContentType.NewPassword)
        Warning()
        if (err != null) Text(err, color = Red, style = Apple.type.footnote, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
        Spacer(Modifier.height(24.dp))
        BigButton(if (busy) "Sealing…" else "Seal my vault", Modifier.padding(horizontal = 16.dp), enabled = !busy && err == null && p1.length >= 8 && p1 == p2) {
            busy = true
            scope.launch { withContext(Dispatchers.Default) { Vault.create(p1.toCharArray()) } }
        }
        if (onRestore != null) {
            Spacer(Modifier.height(10.dp))
            BigButton("Restore from Telegram", Modifier.padding(horizontal = 16.dp), filled = false, icon = Icons.Rounded.CloudDownload) { onRestore() }
            Footnote("Already have a Vault backup? Bring it to this phone.")
        }
    }
}

@Composable
fun UnlockScreen(act: androidx.fragment.app.FragmentActivity, onBiometric: (() -> Unit)?) {
    var forgot by remember { mutableStateOf(false) }
    var p by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { onBiometric?.invoke() }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).statusBarsPadding().imePadding().padding(top = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF101114)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Text("Vault", style = Apple.type.title1, color = Apple.colors.label, modifier = Modifier.padding(top = 18.dp))
        Text("Your documents, sealed.", style = Apple.type.subheadline, color = Apple.colors.secondaryLabel)
        Spacer(Modifier.height(48.dp))
        Field(p, { p = it; wrong = false }, "Vault password", password = true, autofill = ContentType.Password)
        if (wrong) Text("Wrong password", color = Red, style = Apple.type.footnote, modifier = Modifier.padding(8.dp), textAlign = TextAlign.Center)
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
            BigButton("Use fingerprint", Modifier.padding(horizontal = 16.dp), filled = false, icon = Icons.Rounded.Fingerprint) { onBiometric() }
        }
        Text("Forgot password?", color = Apple.colors.accent, style = Apple.type.subheadline,
            modifier = Modifier.padding(top = 18.dp).clip(RoundedCornerShape(8.dp)).clickable { forgot = true }.padding(8.dp))
    }
    if (forgot) ForgotSheet(act) { forgot = false }
}

/** Orange box on setup: nobody can reset this password. */
@Composable
private fun Warning() {
    Row(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(Color(0xFFFFF4E5)).border(1.dp, Color(0xFFFFD8A8), RoundedCornerShape(14.dp)).padding(14.dp)) {
        Icon(Icons.Rounded.Warning, null, tint = Color(0xFFFF9F0A), modifier = Modifier.size(20.dp))
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color(0xFF5C3700))) { append("Nobody can reset this password, ") }
            append("not Telegram, not the app's makers. If you forget it and lose your recovery key, your documents can't be opened, even from the backup.")
        }, style = Apple.type.footnote, color = Color(0xFF7A4A00), modifier = Modifier.padding(start = 10.dp))
    }
}
