package com.vault.docs.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.vault.docs.data.Doc
import com.vault.docs.data.Vault
import com.vault.docs.shareDir
import com.vault.docs.ui.theme.Apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

fun isPdfMime(m: String) = m.contains("pdf")
fun isImageMime(m: String) = m.startsWith("image/")
fun viewable(doc: Doc) = isPdfMime(doc.mime) || isImageMime(doc.mime)
fun extOf(mime: String) = when {
    isPdfMime(mime) -> "pdf"; mime.contains("png") -> "png"; mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
    else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
}

/** Writes a decrypted copy to the share folder (wiped on lock) and hands it to another app to open. */
fun openWith(ctx: Context, doc: Doc, bytes: ByteArray) {
    val f = File(shareDir(ctx.cacheDir), doc.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "document" } + "." + extOf(doc.mime)).apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(ctx, "com.vault.docs.files", f)
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, doc.mime.ifEmpty { "*/*" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    com.vault.docs.AutoLock.away()
    runCatching { ctx.startActivity(Intent.createChooser(i, "Open ${doc.name}")) }
        .onFailure { Toast.makeText(ctx, "No app on this phone opens this file", Toast.LENGTH_SHORT).show() }
}

/** Pages of a PDF (or the one image), rendered on demand. */
private class Pages(val sizes: List<IntSize>, val render: suspend (Int, Int) -> Bitmap?, val close: () -> Unit)

private fun decodeImage(bytes: ByteArray): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0) return null
    var sample = 1
    while (o.outWidth / sample > 4096 || o.outHeight / sample > 4096) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Several images (a card's front and back) as pages, top to bottom. */
private fun imagePages(list: List<ByteArray>): Pages? {
    val bmps = list.mapNotNull(::decodeImage).ifEmpty { return null }
    return Pages(bmps.map { IntSize(it.width, it.height) }, { i, _ -> bmps[i] }, { })
}

private fun openPages(ctx: Context, doc: Doc, bytes: ByteArray): Pages? {
    if (isImageMime(doc.mime)) return imagePages(listOf(bytes))
    if (!isPdfMime(doc.mime)) return null
    // PdfRenderer needs a seekable file: a temp copy in the share folder, deleted on close and on lock.
    val tmp = File(shareDir(ctx.cacheDir), "view_${doc.id}.pdf").apply { writeBytes(bytes) }
    return runCatching {
        val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
        val r = PdfRenderer(pfd)
        val sizes = (0 until r.pageCount).map { i -> r.openPage(i).use { IntSize(it.width, it.height) } }
        val lock = Mutex()
        Pages(sizes, { i, w ->
            lock.withLock {
                withContext(Dispatchers.IO) {
                    r.openPage(i).use { p ->
                        val bmp = Bitmap.createBitmap(w, (w.toFloat() * p.height / p.width).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); bmp
                    }
                }
            }
        }, { runCatching { r.close(); pfd.close() }; tmp.delete() })
    }.getOrElse { tmp.delete(); null }
}

/** Full-screen, black, pinch / double-tap zoom, pages stacked top to bottom. */
@Composable
fun ViewerScreen(nav: Nav, id: String, file: Int = -1) {
    val ctx = LocalContext.current
    val d = vaultData()
    val base = d.docs.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    // A card's photo or PDF is shown like a document of its own.
    val doc = base.files.getOrNull(if (file == -2) 0 else file)?.let { f -> base.copy(blob = f.blob, mime = f.mime, name = "${base.name} · ${f.label}") } ?: base
    BackHandler { nav.back() }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var pages by remember { mutableStateOf<Pages?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(doc.blob) {
        // file -2: every photo of a card (front, then back) on one screen.
        val photos = if (file == -2) base.files.filter { isImageMime(it.mime) }.sortedBy { if (it.label == "Front") 0 else 1 } else emptyList()
        if (photos.isNotEmpty()) {
            val all = withContext(Dispatchers.IO) { photos.mapNotNull { f -> Vault.load(base.copy(blob = f.blob)) { com.vault.docs.sync.Sync.fetch(it) } } }
            bytes = all.firstOrNull()
            pages = withContext(Dispatchers.IO) { imagePages(all) }
            if (pages == null) failed = true
            return@LaunchedEffect
        }
        val b = withContext(Dispatchers.IO) { Vault.load(doc) { com.vault.docs.sync.Sync.fetch(it) } }
        if (b == null) { failed = true; return@LaunchedEffect }
        bytes = b
        pages = withContext(Dispatchers.IO) { openPages(ctx, doc, b) }
        if (pages == null) failed = true
    }
    DisposableEffect(Unit) { onDispose { pages?.close?.invoke() } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val p = pages
        when {
            p != null -> ZoomPages(p)
            failed -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Description, null, tint = Color.White.copy(.6f), modifier = Modifier.size(56.dp))
                Text(if (bytes == null) "This file isn't on this phone yet." else "Vault can't show this file type.", color = Color.White, style = Apple.type.headline,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                bytes?.let { b ->
                    Text("Open in another app", color = Apple.colors.accent, style = Apple.type.headline,
                        modifier = Modifier.padding(top = 18.dp).clickable { openWith(ctx, doc, b) }.padding(10.dp))
                }
            }
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White, strokeWidth = 2.5.dp)
        }
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(.55f)).statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable { nav.back() }.padding(10.dp).size(24.dp))
            Text(doc.name, color = Color.White, style = Apple.type.headline, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.IosShare, "Open in another app", tint = Color.White,
                modifier = Modifier.clip(CircleShape).clickable { bytes?.let { openWith(ctx, doc, it) } }.padding(10.dp).size(24.dp))
        }
    }
}

@Composable
private fun BoxScope.ZoomPages(p: Pages) {
    val density = LocalDensity.current
    var view by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    val gap = with(density) { 8.dp.toPx() }
    val w = view.width.toFloat()
    // Page tops and heights at scale 1, fitted to the screen width.
    val heights = p.sizes.map { if (it.width == 0) 0f else w * it.height / it.width }
    val tops = heights.runningFold(0f) { acc, h -> acc + h + gap }
    val total = (tops.lastOrNull() ?: 0f) - gap
    fun clamp(o: Offset, s: Float): Offset {
        val minX = (w - w * s).coerceAtMost(0f)
        val ch = total * s
        val y = if (ch <= view.height) (view.height - ch) / 2 else o.y.coerceIn(view.height - ch, 0f)
        return Offset(o.x.coerceIn(minX, 0f), y)
    }
    LaunchedEffect(view, total) { off = clamp(off, scale) }
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { view = it }
        .pointerInput(total) {
            detectTapGestures(onDoubleTap = { at ->
                val ns = if (scale > 1.2f) 1f else 2.5f
                val pt = (at - off) / scale
                off = clamp(at - pt * ns, ns); scale = ns
            })
        }
        .pointerInput(total) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val ns = (scale * zoom).coerceIn(1f, 6f)
                val pt = (centroid - off) / scale
                off = clamp(centroid - pt * ns + pan, ns); scale = ns
            }
        }) {
        if (w > 0) Box(Modifier.graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f); scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y
        }) {
            val renderW = (w * 2).toInt().coerceAtMost(2400)
            p.sizes.indices.forEach { i ->
                val top = tops[i] * scale + off.y
                val bottom = (tops[i] + heights[i]) * scale + off.y
                val near = bottom > -view.height && top < view.height * 2
                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, tops[i].toInt()) }
                    .size(with(density) { w.toDp() }, with(density) { heights[i].toDp() }).background(Color.White)) {
                    if (near) {
                        val bmp by produceState<Bitmap?>(null, i, renderW) { value = p.render(i, renderW) }
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                    }
                }
            }
        }
    }
    if (p.sizes.size > 1 || scale > 1.01f) {
        val mid = (view.height / 2f - off.y) / scale
        val page = (tops.indexOfLast { it <= mid }.coerceIn(0, p.sizes.lastIndex)) + 1
        Text(listOfNotNull(if (p.sizes.size > 1) "Page $page of ${p.sizes.size}" else null, if (scale > 1.01f) "${(scale * 100).toInt()}%" else null).joinToString(" · "),
            color = Color.White, style = Apple.type.footnote,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp).clip(CircleShape).background(Color.White.copy(.18f)).padding(horizontal = 12.dp, vertical = 6.dp))
    }
}
