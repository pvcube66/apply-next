package app.applynext.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.Notice
import app.applynext.Job
import app.applynext.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private fun noticeFile(c: Context, job: Job) = File(c.cacheDir, "notice-${job.id}-${job.notification.hashCode()}.pdf")

/** Saves the official notification. Returns false when the link is not a plain PDF. */
private suspend fun fetchNotice(url: String, to: File): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val drive = Regex("drive\\.google\\.com/(?:file/d/|open\\?id=)([\\w-]+)").find(url)
        val link = drive?.let { "https://drive.google.com/uc?export=download&id=${it.groupValues[1]}" } ?: url
        val con = URL(link.replace(" ", "%20")).openConnection() as HttpURLConnection
        con.connectTimeout = 20_000
        con.readTimeout = 30_000
        con.setRequestProperty("User-Agent", "Mozilla/5.0")
        val part = File(to.path + ".part")
        try {
            con.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total < 40_000_000) { "too large" }
                        out.write(buffer, 0, n)
                    }
                }
            }
            val head = part.inputStream().use { input -> ByteArray(1024).let { String(it, 0, maxOf(0, input.read(it)), Charsets.ISO_8859_1) } }
            head.contains("%PDF") && part.renameTo(to)
        } finally {
            part.delete()
        }
    }.getOrDefault(false)
}

private class Topic(val name: String, val pages: List<Int>)

private fun topics(json: String): Pair<Boolean, List<Topic>> {
    val o = JSONObject(json)
    val a = o.getJSONArray("topics")
    return o.getBoolean("readable") to List(a.length()) { i ->
        val t = a.getJSONObject(i)
        val p = t.getJSONArray("pages")
        Topic(t.getString("topic"), List(p.length()) { p.getInt(it) })
    }
}

@Composable
private fun Body(text: String) = SelectionContainer { Text(text, fontSize = 13.sp, lineHeight = 20.sp) }

/** Official links, the notification itself, and everything about the exam. */
@Composable
internal fun OfficialPage(job: Job, onRead: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ready by remember(job.id) { mutableStateOf(noticeFile(context, job).exists()) }
    var busy by remember(job.id) { mutableStateOf(false) }
    var failed by remember(job.id) { mutableStateOf(false) }
    var found by remember(job.id) { mutableStateOf<Pair<Boolean, List<Topic>>?>(null) }
    LaunchedEffect(ready) {
        if (ready) found = runCatching { topics(Notice.guide(noticeFile(context, job))) }.getOrDefault(false to emptyList())
    }

    InfoCard("Official notification") {
        if (job.notification.isEmpty()) {
            Text("The post has no link to it yet. Check the official website below.", color = Dim, fontSize = 13.sp)
        } else if (ready) {
            Button({ onRead(1) }, Modifier.fillMaxWidth().height(48.dp)) { Text("Read it here") }
            val f = found
            if (f == null) Text("Looking for the syllabus and exam details…", color = Dim, fontSize = 13.sp)
            else if (!f.first) Text("This notice is scanned, so it cannot be searched. Please read through it.", color = Dim, fontSize = 13.sp)
            else {
                f.second.forEach { topic ->
                    Text(topic.name, fontSize = 13.sp, color = Dim)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        topic.pages.forEach { p ->
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Bg).clickable { onRead(p) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)) { Text("Page $p", fontSize = 13.sp) }
                        }
                    }
                }
                val missing = listOf("Syllabus", "Exam centres").filter { n -> f.second.none { it.name == n } }
                if (missing.isNotEmpty()) Text("No mention found of: ${missing.joinToString().lowercase()}. " +
                    "It may be in a separate document on the official website.", color = Dim, fontSize = 12.sp)
            }
        } else {
            Button({
                busy = true
                failed = false
                scope.launch {
                    ready = fetchNotice(job.notification, noticeFile(context, job))
                    failed = !ready
                    busy = false
                }
            }, Modifier.fillMaxWidth().height(48.dp), enabled = !busy) {
                Text(if (busy) "Getting it…" else "Get notification, syllabus and centres")
            }
            if (failed) Text("Could not load it here. Open it in the browser instead.", color = Coral, fontSize = 13.sp)
        }
        if (job.notification.isNotEmpty()) OutlinedButton({ context.openLink(job.notification) }, Modifier.fillMaxWidth().height(48.dp)) {
            Text("Open in browser", color = Ink)
        }
    }

    if (job.links.isNotEmpty()) InfoCard("Links from the post") {
        job.links.forEach { (label, url) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bg).clickable { context.openLink(url) }.padding(14.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, fontSize = 14.sp)
                    Text(android.net.Uri.parse(url).host.orEmpty(), fontSize = 11.sp, color = Dim)
                }
                androidx.compose.material3.Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Ink)
            }
        }
    }
    if (job.datesInfo.isNotBlank()) InfoCard("Important dates") { Body(job.datesInfo) }
    if (job.patternInfo.isNotBlank()) InfoCard("Exam pattern and syllabus, from the post") { Body(job.patternInfo) }
    if (job.centresInfo.isNotBlank()) InfoCard("Exam centres, from the post") { Body(job.centresInfo) }
}

/** Shows the notification's pages. Pinch or use the buttons to zoom. */
@Composable
internal fun NoticeReader(job: Job, startPage: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val lock = remember { Mutex() }
    val pdf = remember(job.id) {
        runCatching {
            PdfRenderer(ParcelFileDescriptor.open(noticeFile(context, job), ParcelFileDescriptor.MODE_READ_ONLY))
        }.getOrNull()
    }
    DisposableEffect(pdf) { onDispose { pdf?.close() } }
    BackHandler(onBack = onClose)
    var zoom by remember { mutableFloatStateOf(1f) }
    val list = rememberLazyListState((startPage - 1).coerceIn(0, maxOf(0, (pdf?.pageCount ?: 1) - 1)))

    Column(Modifier.fillMaxSize().background(Bg).pointerInput(Unit) {}.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", background = Color.White, onClick = onClose)
            Text(if (pdf == null) "" else "Page ${list.firstVisibleItemIndex + 1} of ${pdf.pageCount}",
                Modifier.weight(1f).padding(horizontal = 14.dp), fontSize = 14.sp)
            CircleButton(Icons.Outlined.Remove, "Zoom out", background = Color.White) { zoom = (zoom - .5f).coerceAtLeast(1f) }
            Spacer(Modifier.width(8.dp))
            CircleButton(Icons.Outlined.Add, "Zoom in", background = Color.White) { zoom = (zoom + .5f).coerceAtMost(3f) }
        }
        if (pdf == null) {
            Text("This file could not be opened. Use Open in browser.", Modifier.padding(20.dp))
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.size > 1) {
                        zoom = (zoom * event.calculateZoom()).coerceIn(1f, 3f)
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }) {
            val width = maxWidth * zoom
            val pixels = (constraints.maxWidth * (if (zoom > 1.6f) 2f else 1.2f)).toInt().coerceAtMost(2200)
            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                LazyColumn(Modifier.width(width).fillMaxHeight(), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pdf.pageCount) { index ->
                        val image by produceState<Bitmap?>(null, index, pixels) {
                            value = withContext(Dispatchers.IO) {
                                lock.withLock {
                                    runCatching {
                                        pdf.openPage(index).use { page ->
                                            val height = (pixels.toFloat() * page.height / page.width).toInt()
                                            Bitmap.createBitmap(pixels, height, Bitmap.Config.ARGB_8888).also {
                                                it.eraseColor(android.graphics.Color.WHITE)
                                                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                            }
                                        }
                                    }.getOrNull()
                                }
                            }
                        }
                        val bitmap = image
                        if (bitmap != null) Image(bitmap.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth)
                        else Box(Modifier.fillMaxWidth().aspectRatio(.707f).background(Color.White), Alignment.Center) {
                            CircularProgressIndicator(color = Ink)
                        }
                    }
                }
            }
        }
    }
}
