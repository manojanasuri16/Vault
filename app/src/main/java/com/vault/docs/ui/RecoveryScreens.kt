package com.vault.docs.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.vault.docs.data.Bio
import com.vault.docs.data.Vault
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Green = Color(0xFF1F8A3B)

/**
 * Shows a fresh recovery key once. [onBack] adds a back button (from Settings);
 * [onSkip] adds "Not now" (existing vaults, asked once).
 */
@Composable
fun RecoveryKeyScreen(onDone: () -> Unit, onBack: (() -> Unit)? = null, onSkip: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { key = withContext(Dispatchers.Default) { Vault.newRecoveryKey() } }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).then(if (onBack == null) Modifier.statusBarsPadding() else Modifier).navigationBarsPadding()) {
        if (onBack != null) TopBar("Settings", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = if (onBack == null) 40.dp else 0.dp)) {
            Box(Modifier.padding(start = 20.dp, bottom = 18.dp).size(64.dp).clip(RoundedCornerShape(20.dp)).background(Green), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Key, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            LargeTitle("Your recovery key", "If you forget your password, this key opens your vault, on any phone. Keep it somewhere safe, away from this phone: your password manager, a printout, or a note at home.")
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF101114)).padding(vertical = 22.dp, horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val k = key
                if (k == null) Text("Making your key…", color = Color(0xFF8E93A3), style = Apple.type.subheadline)
                else Text(k.split("-").chunked(3).joinToString("\n") { it.joinToString("-") }, color = Color.White, textAlign = TextAlign.Center,
                    style = Apple.type.title3.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold))
                Text("Shown once. You can make a new one in Settings.", color = Color(0xFF8E93A3), style = Apple.type.caption1, modifier = Modifier.padding(top = 10.dp))
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Copy", Modifier.weight(1f), filled = false) { key?.let { copyKey(ctx, it) } }
                BigButton("Share…", Modifier.weight(1f), filled = false) {
                    key?.let { com.vault.docs.AutoLock.away(); ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Vault recovery key: $it"), "Save recovery key")) }
                }
            }
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).clip(RoundedCornerShape(10.dp)).clickable { saved = !saved }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(if (saved) Green else Apple.colors.fill), contentAlignment = Alignment.Center) {
                    if (saved) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Text("I've saved my recovery key somewhere safe", style = Apple.type.subheadline, color = Apple.colors.label, modifier = Modifier.padding(start = 12.dp))
            }
        }
        BigButton(if (onBack != null) "Done" else "Open my vault", Modifier.padding(16.dp), enabled = saved && key != null) { onDone() }
        if (onSkip != null) Text("Not now", color = Apple.colors.secondaryLabel, style = Apple.type.subheadline,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { onSkip() }.padding(bottom = 16.dp, top = 2.dp))
    }
}

/** Copies as sensitive (hidden in the clipboard preview) and clears it after a minute. */
private fun copyKey(ctx: Context, key: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    val clip = ClipData.newPlainText("Recovery key", key)
    if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    cm.setPrimaryClip(clip)
    Toast.makeText(ctx, "Copied. Clears in a minute.", Toast.LENGTH_SHORT).show()
    android.os.Handler(ctx.mainLooper).postDelayed({ runCatching { if (cm.primaryClip?.getItemAt(0)?.text == key) cm.clearPrimaryClip() } }, 60_000)
}

/** Forgot password: recovery key (any phone) or fingerprint (this phone), then a new password. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotSheet(act: FragmentActivity, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("") }          // "", "key", "bio"
    var bioKey by remember { mutableStateOf<ByteArray?>(null) }
    var rk by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val hasKey = remember { Vault.hasRecovery }
    val hasBio = remember { Bio.enabled(act) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Apple.colors.groupedBackground) {
        Column(Modifier.padding(bottom = 24.dp).imePadding()) {
            Text("Forgot password?", style = Apple.type.title2, color = Apple.colors.label, modifier = Modifier.padding(horizontal = 20.dp))
            Text(when (mode) {
                "key" -> "Enter your recovery key, then choose a new password. Your documents stay as they are."
                "bio" -> "Fingerprint confirmed. Choose a new password."
                else -> "Choose a way to set a new password. Your documents stay as they are."
            }, style = Apple.type.subheadline, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            Spacer(Modifier.height(10.dp))
            if (mode == "") {
                if (!hasKey && !hasBio) {
                    Footnote("This vault has no recovery key and fingerprint unlock is off, so the password can't be reset. If you can't remember it, the documents can't be opened.")
                } else Group {
                    if (hasKey) Cell("Use recovery key", "Works on any phone", icon = Icons.Rounded.Key, iconColor = Green, divider = false, chevron = true) { mode = "key" }
                    if (hasBio) Cell("Use fingerprint", "Only on this phone", icon = Icons.Rounded.Fingerprint, iconColor = Color(0xFF0A84FF), divider = hasKey, chevron = true) {
                        Bio.recover(act) { k -> bioKey = k; mode = "bio" }
                    }
                }
            } else {
                if (mode == "key") { Field(rk, { rk = it.uppercase(); err = null }, "XXXX-XXXX-XXXX-…", mono = true); Spacer(Modifier.height(10.dp)) }
                Field(p1, { p1 = it; err = null }, "New password", password = true, autofill = ContentType.NewPassword)
                Spacer(Modifier.height(10.dp))
                Field(p2, { p2 = it; err = null }, "Same password again", password = true, autofill = ContentType.NewPassword)
                val bad = when { p1.isNotEmpty() && p1.length < 8 -> "At least 8 characters"; p2.isNotEmpty() && p1 != p2 -> "Passwords don't match"; else -> null }
                (err ?: bad)?.let { Text(it, color = Red, style = Apple.type.footnote, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)) }
                Spacer(Modifier.height(16.dp))
                BigButton(if (busy) "Setting…" else "Set new password", Modifier.padding(horizontal = 16.dp),
                    enabled = !busy && bad == null && p1.length >= 8 && p1 == p2 && (mode == "bio" || rk.count { it.isLetterOrDigit() } >= 24)) {
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) {
                            if (mode == "key") Vault.resetWithRecovery(rk, p1.toCharArray()) else bioKey?.let { Vault.resetWithKey(it, p1.toCharArray()) } ?: false
                        }
                        busy = false
                        if (ok) onClose() else err = if (mode == "key") "That recovery key doesn't match this vault" else "Couldn't reset. Try again."
                    }
                }
            }
        }
    }
}
