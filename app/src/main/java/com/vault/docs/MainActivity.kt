package com.vault.docs

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.vault.docs.data.Vault
import com.vault.docs.sync.Sync
import com.vault.docs.ui.Root
import com.vault.docs.ui.theme.Appearance
import com.vault.docs.ui.theme.VaultTheme
import java.io.File

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // No screenshots, and a blank card in Recents (debug builds allow them, for testing).
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        Vault.init(this)
        Sync.init(this)
        Vault.onChange = { Sync.schedule() }
        ProcessLifecycleOwner.get().lifecycle.addObserver(AutoLock)
        // Keep the expiry alarms in step with the vault while it is open.
        lifecycleScope.launch {
            Vault.data.collect { d -> if (Vault.unlocked.value) {
                com.vault.docs.data.Reminders.sync(this@MainActivity, d.docs)
                if (d.docs.any { it.expiry.isNotBlank() } && android.os.Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
            } }
        }
        setContent { VaultTheme(Appearance(mode = "light", color = "green")) { Root(this) } }
    }
}

/** Locks the vault once the app has been in the background for a minute, and clears shared copies. */
private object AutoLock : DefaultLifecycleObserver {
    private const val AFTER_MS = 60_000L
    private var leftAt = 0L
    override fun onStop(owner: LifecycleOwner) { leftAt = SystemClock.elapsedRealtime() }
    override fun onStart(owner: LifecycleOwner) {
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > AFTER_MS) Vault.lock()
        leftAt = 0L
    }
}

/** Decrypted copies made for sharing live here and are wiped on lock. */
fun shareDir(cacheDir: File) = File(cacheDir, "share").apply { mkdirs() }
