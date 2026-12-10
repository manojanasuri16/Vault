package com.vault.docs.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.vault.docs.MainActivity
import com.vault.docs.R
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Expiry reminders 30 days, 7 days and on the day (9 am). The vault is encrypted and locked in the
 * background, so the schedule is kept in plain text with no document names: just "when" and "how many days".
 */
object Reminders {
    private val DAYS = listOf(30, 7, 0)
    private fun file(ctx: Context) = File(ctx.filesDir, "reminders")

    fun sync(ctx: Context, docs: List<Doc>) {
        val now = System.currentTimeMillis()
        val lines = docs.flatMap { d ->
            val exp = runCatching { LocalDate.parse(d.expiry) }.getOrNull() ?: return@flatMap emptyList()
            DAYS.map { n -> exp.minusDays(n.toLong()).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() to n }
        }.filter { it.first > now }.sortedBy { it.first }
        file(ctx).writeText(lines.joinToString("\n") { "${it.first}\t${it.second}" })
        arm(ctx)
    }

    private fun read(ctx: Context) = runCatching {
        file(ctx).readLines().filter { it.isNotBlank() }.map { it.split("\t").let { p -> p[0].toLong() to p[1].toInt() } }
    }.getOrDefault(emptyList())

    fun arm(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, Receiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val next = read(ctx).minOfOrNull { it.first }
        if (next == null) am.cancel(pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }

    fun fire(ctx: Context) {
        val now = System.currentTimeMillis()
        val (due, rest) = read(ctx).partition { it.first <= now + 60_000 }
        file(ctx).writeText(rest.joinToString("\n") { "${it.first}\t${it.second}" })
        due.groupBy { it.second }.forEach { (n, list) -> notify(ctx, n, list.size) }
        arm(ctx)
    }

    private fun notify(ctx: Context, days: Int, count: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("expiry", "Expiry reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val what = if (count == 1) "A document" else "$count documents"
        val text = when (days) { 0 -> "$what expire${if (count == 1) "s" else ""} today"; else -> "$what expire${if (count == 1) "s" else ""} in $days days" }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(days, NotificationCompat.Builder(ctx, "expiry").setSmallIcon(R.drawable.ic_fg)
            .setContentTitle("Vault").setContentText("$text. Open Vault to see which.").setContentIntent(open).setAutoCancel(true).build())
    }

    class Receiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            if (i.action == Intent.ACTION_BOOT_COMPLETED) arm(ctx) else fire(ctx)
        }
    }
}
