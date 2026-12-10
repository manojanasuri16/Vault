package com.vault.docs.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/** Debug builds only: fills a new vault with made-up documents for store screenshots. */
object DemoSeed {
    private const val DAY = 86_400_000L

    private fun page(title: String, sub: String, color: Int, card: Boolean): ByteArray {
        val w = if (card) 1000 else 900; val h = if (card) 630 else 1270
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(if (card) color else 0xFFFFFFFF.toInt())
        p.color = if (card) 0x33FFFFFF else color; c.drawRect(0f, 0f, w.toFloat(), if (card) 130f else 150f, p)
        p.color = if (card) 0xFFFFFFFF.toInt() else 0xFF111111.toInt(); p.textSize = 54f; p.isFakeBoldText = true
        c.drawText(title, 50f, if (card) 220f else 250f, p)
        p.isFakeBoldText = false; p.textSize = 34f; p.color = if (card) 0xDDFFFFFF.toInt() else 0xFF666666.toInt()
        c.drawText(sub, 50f, if (card) 280f else 310f, p)
        p.color = if (card) 0x55FFFFFF else 0xFFDDDDDD.toInt()
        val rows = if (card) 3 else 16
        for (i in 0 until rows) c.drawRoundRect(RectF(50f, (if (card) 360f else 380f) + i * 50f, w - 50f - (i % 3) * 120f, (if (card) 380f else 400f) + i * 50f), 8f, 8f, p)
        if (card) { p.color = 0x66FFFFFF; c.drawRoundRect(RectF(w - 230f, 200f, w - 50f, 420f), 16f, 16f, p) }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    fun run(ctx: Context) {
        Vault.create("demo1234".toCharArray())
        ctx.getSharedPreferences("vault", 0).edit().putBoolean("recoverySkipped", true).apply()
        val now = System.currentTimeMillis()
        fun folder(id: String, name: String, color: Long, icon: String, parent: String) = Vault.saveFolder(Folder(id, name, color, icon, parent = parent))
        folder("nokia", "Nokia", 0xFF007AFF, "work", "work")
        folder("bosch", "Bosch", 0xFFFF2D55, "work", "work")
        folder("pay", "Payslips", 0xFF30B0C7, "bank", "bosch")
        folder("appr", "Appraisals", 0xFFAF52DE, "work", "bosch")
        folder("c10", "Class 10", 0xFFFF9500, "school", "edu")
        folder("inter", "Intermediate", 0xFFC93400, "school", "edu")
        folder("btech", "BTech", 0xFF5856D6, "school", "edu")
        fun doc(folderId: String, name: String, daysAgo: Int, number: String = "", expiresIn: Int? = null, wallet: Boolean = false, card: Boolean = false, color: Int = 0xFF1F3A5F.toInt(), note: String = "") {
            val d = Vault.addDoc(Doc("", folderId, name, number, expiresIn?.let { LocalDate.now().plusDays(it.toLong()).toString() } ?: "", wallet, "image/jpeg", note = note),
                page(name, number.ifEmpty { "Sample document" }, color, card))
            Vault.saveDoc(d.copy(added = now - daysAgo * DAY))
        }
        doc("ids", "PAN card", 400, "ABCDE1234F", wallet = true, card = true, color = 0xFF3A37A8.toInt())
        doc("ids", "Passport", 380, "Z1234567", expiresIn = 41, wallet = true, card = true, color = 0xFF1F3A5F.toInt())
        doc("ids", "Driving licence", 300, "TS09 20190012345", expiresIn = 210, wallet = true, card = true, color = 0xFFB5472B.toInt())
        doc("bank", "Debit card", 200, "4111 1111 1111 4821", expiresIn = 600, wallet = true, card = true, color = 0xFF2F6B4F.toInt())
        doc("bank", "Bank passbook", 500)
        doc("bosch", "Offer letter", 420, note = "Joining date and notice period on page 2.")
        doc("bosch", "Compensation letter", 250)
        doc("bosch", "Employee ID", 410, card = true, color = 0xFFB0102C.toInt())
        listOf("Nov", "Oct", "Sep", "Aug").forEachIndexed { i, m -> doc("pay", "Payslip $m 2026", 10 + 30 * i) }
        doc("appr", "Appraisal 2026", 120)
        doc("nokia", "Experience letter", 430)
        doc("nokia", "Relieving letter", 430)
        doc("btech", "BTech degree", 900)
        doc("btech", "Consolidated marks", 900)
        doc("inter", "Intermediate marks memo", 1600)
        doc("c10", "Class 10 marks memo", 2300)
        val n = Vault.addNote("bosch"); Vault.saveDoc(n.copy(name = "HR contacts", note = "Payroll: payroll@example.com\nHR partner: ext. 4410"))
        val w = Vault.addNote("other"); Vault.saveDoc(w.copy(name = "Wi-Fi at home", note = "Network: Home-5G"))
    }
}
