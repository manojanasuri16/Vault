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
        com.vault.docs.appdrop.AppDropUpdater.init(application, "https://appdrop-store.vercel.app", "vault")
        Vault.init(this)
        if (BuildConfig.DEBUG && intent.getBooleanExtra("demo", false) && !Vault.isSetUp) com.vault.docs.data.DemoSeed.run(this)
        Sync.init(this)
        Vault.onChange = { Sync.schedule() }
        AutoLock.prefs = getSharedPreferences("vault", 0)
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

    override fun onResume() { super.onResume(); com.vault.docs.appdrop.AppDropUpdater.check(this) }
}

/**
 * Locks the vault when the app leaves the screen (screen off, home, another app), after the delay picked in
 * Settings (default: at once). Opening a picker, the scanner or a share sheet is allowed 5 minutes away.
 */
object AutoLock : DefaultLifecycleObserver {
    val CHOICES = listOf(0 to "Immediately", 60 to "After 1 minute", 300 to "After 5 minutes")
    var prefs: android.content.SharedPreferences? = null
    var seconds: Int
        get() = prefs?.getInt("lockAfter", 0) ?: 0
        set(v) { prefs?.edit()?.putInt("lockAfter", v)?.apply() }
    private var leftAt = 0L
    private var awayOk = false
    /** Call just before opening another app's screen on purpose (file picker, scanner, share, open with). */
    fun away() { awayOk = true }
    override fun onStop(owner: LifecycleOwner) {
        leftAt = SystemClock.elapsedRealtime()
        if (!awayOk && seconds == 0) Vault.lock()
    }
    override fun onStart(owner: LifecycleOwner) {
        val limit = if (awayOk) maxOf(seconds, 300) else seconds
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > limit * 1000L) Vault.lock()
        leftAt = 0L; awayOk = false
    }
}

/** Decrypted copies made for sharing live here and are wiped on lock. */
fun shareDir(cacheDir: File) = File(cacheDir, "share").apply { mkdirs() }
