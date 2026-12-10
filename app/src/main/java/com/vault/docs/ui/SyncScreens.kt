package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vault.docs.sync.Sync
import com.vault.docs.sync.SyncStatus
import com.vault.docs.sync.Tg
import com.vault.docs.sync.TgState
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

val TgBlue = Color(0xFF2AABEE)

fun syncLine(s: SyncStatus): String = when (s) {
    SyncStatus.Off -> "Off"
    is SyncStatus.Working -> s.what + "…"
    is SyncStatus.Done -> "Up to date · " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(s.at))
    is SyncStatus.Failed -> "Couldn't sync: " + s.why
}

/** The Settings row. */
@Composable
fun SyncCell(nav: Nav) {
    val status by Sync.status.collectAsStateWithLifecycle()
    val tg by Tg.state.collectAsStateWithLifecycle()
    Group {
        Cell("Telegram backup", if (!Tg.configured) "Not available in this build" else if (Sync.enabled) syncLine(status) else "Off · keep a copy in your own Telegram",
            icon = Icons.Rounded.CloudSync, iconColor = TgBlue, divider = false, chevron = Tg.configured,
            trail = { if (status is SyncStatus.Working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Apple.colors.secondaryLabel) }) {
            if (Tg.configured) nav.go(Route.Sync)
        }
    }
    if (tg is TgState.Ready && status is SyncStatus.Failed) Footnote("Will try again after your next change, or tap to sync now.")
}

@Composable
fun SyncScreen(nav: Nav) {
    val status by Sync.status.collectAsStateWithLifecycle()
    val tg by Tg.state.collectAsStateWithLifecycle()
    val on by Sync.on.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Tg.start() }
    Page({ TopBar("Settings", { nav.back() }) }) {
        Header(Icons.Rounded.CloudSync, "Telegram backup", "Your documents are copied, encrypted, to a private channel in your own Telegram account. Use it to restore on a new phone.")
        if (on && tg is TgState.Ready) {
            val r = tg as TgState.Ready
            Section("Account")
            Group {
                Cell(r.name.ifBlank { "Telegram" }, "+" + r.phone.trimStart('+'), icon = Icons.Rounded.Person, iconColor = TgBlue, divider = false)
                Cell(Sync.TITLE, "Private channel · only you can see it", icon = Icons.Rounded.Campaign, iconColor = Color(0xFF8E8E93))
            }
            Section("Status")
            Group {
                Cell(syncLine(status), icon = when (status) { is SyncStatus.Failed -> Icons.Rounded.ErrorOutline; is SyncStatus.Done -> Icons.Rounded.CloudDone; else -> Icons.Rounded.CloudUpload },
                    iconColor = if (status is SyncStatus.Failed) Red else Color(0xFF34C759), divider = false,
                    trail = { if (status is SyncStatus.Working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Apple.colors.secondaryLabel) })
                Cell("Sync now", icon = Icons.Rounded.Sync, iconColor = Apple.colors.accent, titleColor = Apple.colors.accent) { Sync.schedule(0) }
            }
            Footnote("Only encrypted files leave this phone. Telegram can't read your documents or their names.")
            Spacer(Modifier.height(20.dp))
            Group { Cell("Turn off and log out", icon = Icons.Rounded.Logout, iconColor = Red, titleColor = Red, divider = false) { scope.launch { Sync.disable() } } }
            Footnote("Turning off keeps everything on this phone. The channel stays in your Telegram until you delete it.")
        } else {
            TelegramLogin(tg) { Sync.enable() }
        }
        BottomSpace()
    }
}

@Composable
private fun Header(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(TgBlue), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Text(title, style = Apple.type.title2, color = Apple.colors.label, modifier = Modifier.padding(top = 14.dp))
        Text(sub, style = Apple.type.subheadline, color = Apple.colors.secondaryLabel, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Phone → code → 2-step password. Calls [onReady] once logged in. */
@Composable
fun TelegramLogin(tg: TgState, onReady: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by remember(tg::class) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tg) { if (tg is TgState.Ready) onReady() }
    fun go(block: suspend () -> Unit) { busy = true; err = null; scope.launch { runCatching { block() }.onFailure { err = friendly(it.message) }; busy = false } }

    when (tg) {
        TgState.NotConfigured -> Footnote("This build of Vault wasn't set up for Telegram.")
        TgState.Starting, TgState.LoggedOut -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = TgBlue) }
        TgState.WaitPhone -> {
            Section("Phone number")
            Field(input, { input = it }, "+91 98765 43210", phone = true)
            Footnote("The number of your Telegram account, with the country code.")
            Spacer(Modifier.height(16.dp))
            BigButton(if (busy) "Sending code…" else "Send code", Modifier.padding(horizontal = 16.dp), enabled = !busy && input.count { it.isDigit() } >= 8) {
                go { Tg.sendPhone(input.filter { it.isDigit() || it == '+' }.let { if (it.startsWith("+")) it else "+$it" }) }
            }
        }
        is TgState.WaitCode -> {
            Section("Login code")
            Field(input, { input = it.filter(Char::isDigit).take(6) }, "5-digit code", number = true)
            Footnote("Telegram sent it to your Telegram app (or by SMS) for ${tg.phone}.")
            Spacer(Modifier.height(16.dp))
            BigButton(if (busy) "Checking…" else "Continue", Modifier.padding(horizontal = 16.dp), enabled = !busy && input.length >= 5) { go { Tg.sendCode(input) } }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.TextButton(onClick = { go { Tg.restart() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Send a new code or change number", color = Apple.colors.accent, style = Apple.type.subheadline)
            }
        }
        is TgState.WaitPassword -> {
            Section("Two-step verification")
            Field(input, { input = it }, if (tg.hint.isBlank()) "Telegram password" else "Hint: ${tg.hint}", password = true)
            Footnote("Your account has a cloud password. This is your Telegram password, not your vault password.")
            Spacer(Modifier.height(16.dp))
            BigButton(if (busy) "Checking…" else "Log in", Modifier.padding(horizontal = 16.dp), enabled = !busy && input.isNotEmpty()) { go { Tg.sendPassword(input) } }
        }
        is TgState.Unsupported -> Footnote(tg.what)
        is TgState.Ready -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = TgBlue) }
    }
    err?.let { Text(it, color = Red, style = Apple.type.footnote, modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp)) }
    if (tg == TgState.WaitPhone || tg == TgState.NotConfigured) OwnKeys()
}

/** Advanced: log in through the user's own api_id / api_hash from my.telegram.org. */
@Composable
private fun OwnKeys() {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf(Tg.customId?.toString() ?: "") }
    var hash by remember { mutableStateOf("") }
    Spacer(Modifier.height(28.dp))
    Section("Advanced")
    Group {
        Cell("Use my own API keys", if (Tg.customId != null) "On · api_id ${Tg.customId}" else "Optional · from my.telegram.org",
            icon = Icons.Rounded.Key, iconColor = Color(0xFF8E8E93), divider = false, chevron = true) { open = true }
    }
    if (open) androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Your own API keys") },
        text = {
            Column {
                Text("Get them at my.telegram.org → API development tools. Leave empty to use Vault's built-in keys.", style = Apple.type.footnote, color = Apple.colors.secondaryLabel)
                Spacer(Modifier.height(12.dp))
                Field(id, { id = it.filter(Char::isDigit) }, "api_id", number = true)
                Spacer(Modifier.height(8.dp))
                Field(hash, { hash = it.trim() }, "api_hash")
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            open = false
            val n = id.toIntOrNull()
            scope.launch { Tg.useKeys(n, hash.takeIf { n != null && it.length == 32 }) }
        }) { Text("Save") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("Cancel") } },
    )
}

private fun friendly(m: String?): String = when {
    m == null -> "Something went wrong"
    "PHONE_NUMBER_INVALID" in m -> "That phone number isn't valid"
    "PHONE_CODE_INVALID" in m -> "Wrong code"
    "PHONE_CODE_EXPIRED" in m -> "The code expired. Tap Send a new code below."
    "PASSWORD_HASH_INVALID" in m -> "Wrong Telegram password"
    "FLOOD_WAIT" in m || "Too Many Requests" in m -> "Too many tries. Wait a while and try again."
    else -> m
}

/** First screen alternative: log in to Telegram and bring an existing vault back. */
@Composable
fun RestoreScreen(onBack: () -> Unit, onRestored: () -> Unit) {
    val tg by Tg.state.collectAsStateWithLifecycle()
    var phase by remember { mutableStateOf("login") }
    LaunchedEffect(Unit) { Tg.start() }
    LaunchedEffect(phase) {
        if (phase == "restoring") phase = runCatching { if (Sync.restore()) "done" else "none" }.getOrElse { "error:" + (it.message ?: "") }
        if (phase == "done") { Sync.enable(); onRestored() }
    }
    Column(Modifier.fillMaxSize().background(Apple.colors.groupedBackground).imePadding()) {
        TopBar("Back", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Header(Icons.Rounded.CloudDownload, "Restore from Telegram", "Log in to the Telegram account you backed up to. Then unlock with your vault password.")
            when {
                phase == "login" -> TelegramLogin(tg) { phase = "restoring" }
                phase == "restoring" || phase == "done" -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = TgBlue) }
                phase == "none" -> { Footnote("No Vault backup was found in this Telegram account."); Spacer(Modifier.height(16.dp)); BigButton("Try again", Modifier.padding(horizontal = 16.dp), filled = false) { phase = "restoring" } }
                else -> { Footnote("Couldn't restore: ${phase.removePrefix("error:")}"); Spacer(Modifier.height(16.dp)); BigButton("Try again", Modifier.padding(horizontal = 16.dp), filled = false) { phase = "restoring" } }
            }
        }
    }
}
