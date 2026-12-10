package com.vault.docs.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vault.docs.data.Bio
import com.vault.docs.data.Vault
import com.vault.docs.shareDir
import com.vault.docs.ui.theme.Apple

enum class Tab(val label: String, val off: ImageVector, val on: ImageVector) {
    Wallet("Wallet", Icons.Outlined.AccountBalanceWallet, Icons.Rounded.AccountBalanceWallet),
    Vault("Vault", Icons.Outlined.Folder, Icons.Rounded.Folder),
    Due("Due", Icons.Outlined.Event, Icons.Rounded.Event),
    Settings("Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
}

sealed interface Route {
    data class Home(val tab: Tab) : Route
    data class FolderR(val id: String) : Route
    data class DocR(val id: String) : Route
    data object Folders : Route
    data object Sync : Route
    data class NoteR(val id: String) : Route
    data object Recovery : Route
    data class ViewR(val id: String, val file: Int = -1) : Route
    data class EditCard(val id: String?, val folderId: String? = null) : Route
    data class EditFolder(val id: String?, val parent: String = "") : Route
    /** New doc from picked file ([uri]) or editing an existing one ([id]). */
    data class EditDoc(val id: String?, val uri: Uri?, val folderId: String?) : Route
}

class Nav {
    val stack = mutableStateListOf<Route>(Route.Home(Tab.Vault))
    val top get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun tab(t: Tab) { stack.clear(); stack.add(Route.Home(t)) }
}

@Composable
fun Root(act: FragmentActivity) {
    val unlocked by Vault.unlocked.collectAsStateWithLifecycle()
    var setUp by remember { mutableStateOf(Vault.isSetUp) }
    var restoring by remember { mutableStateOf(false) }
    // Ask for a recovery key once per unlock when the vault has none (new vaults can't skip).
    var askRecovery by remember { mutableStateOf<Boolean?>(null) }
    val prefs = remember { act.getSharedPreferences("vault", 0) }
    LaunchedEffect(unlocked) {
        if (unlocked) {
            askRecovery = if (Vault.hasRecovery || prefs.getBoolean("recoverySkipped", false)) null else !setUp
            setUp = true; com.vault.docs.sync.Sync.schedule(0)
        } else shareDir(act.cacheDir).listFiles()?.forEach { it.delete() }
    }
    when {
        !setUp && restoring -> { BackHandler { restoring = false }; RestoreScreen({ restoring = false }) { setUp = Vault.isSetUp; restoring = false } }
        !setUp -> SetupScreen(onRestore = if (com.vault.docs.sync.Tg.configured) ({ restoring = true }) else null)
        !unlocked -> UnlockScreen(act, if (Bio.enabled(act)) ({ Bio.unlock(act) }) else null)
        askRecovery != null -> RecoveryKeyScreen(onDone = { askRecovery = null },
            onSkip = if (askRecovery == false) ({ prefs.edit().putBoolean("recoverySkipped", true).apply(); askRecovery = null }) else null)
        else -> Main(act)
    }
}

@Composable
private fun Main(act: FragmentActivity) {
    val nav = remember { Nav() }
    BackHandler(nav.stack.size > 1) { nav.back() }
    LaunchedEffect(Unit) { Vault.tidyCards() }
    val pickFolder = remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) nav.go(Route.EditDoc(null, uri, pickFolder.value))
    }
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val uri = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pdf?.uri
        if (uri != null) nav.go(Route.EditDoc(null, uri, pickFolder.value))
    }
    val scan: (String?) -> Unit = { f ->
        pickFolder.value = f
        val opts = com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(false).setResultFormats(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(opts).getStartScanIntent(act)
            .addOnSuccessListener { com.vault.docs.AutoLock.away(); scanner.launch(androidx.activity.result.IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { android.widget.Toast.makeText(act, "Scanner unavailable: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
    }
    val add: (String?) -> Unit = { pickFolder.value = it; com.vault.docs.AutoLock.away(); picker.launch(arrayOf("*/*")) }

    Box(Modifier.fillMaxSize().background(Apple.colors.groupedBackground)) {
        AnimatedContent(nav.top, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "nav") { r ->
            Box(Modifier.fillMaxSize()) {
                when (r) {
                    is Route.Home -> when (r.tab) {
                        Tab.Wallet -> WalletScreen(nav)
                        Tab.Vault -> VaultScreen(nav)
                        Tab.Due -> DueScreen(nav)
                        Tab.Settings -> SettingsScreen(nav, act)
                    }
                    is Route.FolderR -> FolderScreen(nav, r.id)
                    is Route.DocR -> DocScreen(nav, r.id, act)
                    Route.Folders -> FoldersScreen(nav)
                    Route.Sync -> SyncScreen(nav)
                    is Route.NoteR -> NoteScreen(nav, r.id)
                    is Route.ViewR -> ViewerScreen(nav, r.id, r.file)
                    is Route.EditCard -> CardEditScreen(nav, r.id, r.folderId, act)
                    Route.Recovery -> RecoveryKeyScreen(onDone = { nav.back() }, onBack = { nav.back() })
                    is Route.EditFolder -> EditFolderScreen(nav, r.id, r.parent)
                    is Route.EditDoc -> EditDocScreen(nav, r, act)
                }
            }
        }
        val top = nav.top
        if (top is Route.Home) TabBar(top.tab, Modifier.align(Alignment.BottomCenter)) { nav.tab(it) }
        if ((top is Route.Home && top.tab != Tab.Settings) || top is Route.FolderR) {
            val folderId = (top as? Route.FolderR)?.id
            Fab(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 18.dp, bottom = if (top is Route.Home) 76.dp else 20.dp),
                onDoc = { add(folderId) }, onScan = { scan(folderId) }, onCard = { nav.go(Route.EditCard(null, folderId?.takeIf { it != "bank" } ?: Vault.cardsFolder())) },
                onFolder = folderId?.let { p -> { nav.go(Route.EditFolder(null, p)) } },
                onNote = { nav.go(Route.NoteR(Vault.addNote(folderId ?: "other").id)) })
        }
    }
}

@Composable
private fun TabBar(sel: Tab, modifier: Modifier, onTab: (Tab) -> Unit) {
    Column(modifier.fillMaxWidth().background(Apple.colors.bar)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Apple.colors.separator))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(58.dp)) {
            Tab.entries.forEach { t ->
                val on = t == sel
                Column(Modifier.weight(1f).fillMaxHeight().clickable { onTab(t) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(if (on) t.on else t.off, null, tint = if (on) Apple.colors.label else Apple.colors.secondaryLabel, modifier = Modifier.size(25.dp))
                    Text(t.label, modifier = Modifier.padding(top = 2.dp), style = Apple.type.caption2.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), color = if (on) Apple.colors.label else Apple.colors.secondaryLabel)
                }
            }
        }
    }
}

@Composable
private fun Fab(modifier: Modifier, onDoc: () -> Unit, onScan: () -> Unit, onFolder: (() -> Unit)?, onNote: () -> Unit, onCard: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(Modifier.size(56.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(Apple.colors.accent).clickable { open = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, "Add", tint = Color.White, modifier = Modifier.size(30.dp))
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Apple.colors.cell) {
            androidx.compose.material3.DropdownMenuItem({ Text("Add document", style = Apple.type.body) }, { open = false; onDoc() },
                leadingIcon = { Icon(Icons.Rounded.NoteAdd, null, tint = Apple.colors.accent) })
            androidx.compose.material3.DropdownMenuItem({ Text("Add card", style = Apple.type.body) }, { open = false; onCard() },
                leadingIcon = { Icon(Icons.Rounded.CreditCard, null, tint = Apple.colors.accent) })
            androidx.compose.material3.DropdownMenuItem({ Text("Scan document", style = Apple.type.body) }, { open = false; onScan() },
                leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null, tint = Apple.colors.accent) })
            androidx.compose.material3.DropdownMenuItem({ Text("New note", style = Apple.type.body) }, { open = false; onNote() },
                leadingIcon = { Icon(Icons.Rounded.StickyNote2, null, tint = NoteYellow) })
            if (onFolder != null) androidx.compose.material3.DropdownMenuItem({ Text("New folder here", style = Apple.type.body) }, { open = false; onFolder() },
                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, tint = Apple.colors.accent) })
        }
    }
}

/** Bottom space so lists clear the tab bar and the add button. */
@Composable
fun BottomSpace() = Spacer(Modifier.navigationBarsPadding().height(150.dp))
