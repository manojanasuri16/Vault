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
    data class EditFolder(val id: String?) : Route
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
    LaunchedEffect(unlocked) {
        if (unlocked) { setUp = true; com.vault.docs.sync.Sync.schedule(0) } else shareDir(act.cacheDir).listFiles()?.forEach { it.delete() }
    }
    when {
        !setUp && restoring -> { BackHandler { restoring = false }; RestoreScreen({ restoring = false }) { setUp = Vault.isSetUp; restoring = false } }
        !setUp -> SetupScreen(onRestore = if (com.vault.docs.sync.Tg.configured) ({ restoring = true }) else null)
        !unlocked -> UnlockScreen(if (Bio.enabled(act)) ({ Bio.unlock(act) }) else null)
        else -> Main(act)
    }
}

@Composable
private fun Main(act: FragmentActivity) {
    val nav = remember { Nav() }
    BackHandler(nav.stack.size > 1) { nav.back() }
    val pickFolder = remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) nav.go(Route.EditDoc(null, uri, pickFolder.value))
    }
    val add: (String?) -> Unit = { pickFolder.value = it; picker.launch(arrayOf("application/pdf", "image/*")) }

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
                    is Route.EditFolder -> EditFolderScreen(nav, r.id)
                    is Route.EditDoc -> EditDocScreen(nav, r, act)
                }
            }
        }
        val top = nav.top
        if (top is Route.Home) TabBar(top.tab, Modifier.align(Alignment.BottomCenter)) { nav.tab(it) }
        if ((top is Route.Home && top.tab != Tab.Settings) || top is Route.FolderR) {
            Fab(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 18.dp, bottom = if (top is Route.Home) 76.dp else 20.dp)) {
                add((top as? Route.FolderR)?.id)
            }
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
private fun Fab(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(56.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(Apple.colors.accent).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, "Add document", tint = Color.White, modifier = Modifier.size(30.dp))
    }
}

/** Bottom space so lists clear the tab bar and the add button. */
@Composable
fun BottomSpace() = Spacer(Modifier.navigationBarsPadding().height(150.dp))
