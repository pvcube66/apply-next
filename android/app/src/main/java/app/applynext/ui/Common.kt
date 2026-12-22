package app.applynext.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import app.applynext.Board
import app.applynext.Job
import app.applynext.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sin
import kotlin.random.Random

/**
 * Photos are decoded off the main thread when first shown, so only what is on screen takes memory.
 * List rows get a small copy; only a few full-size ones are kept.
 */
object Photos {
    private val ids = mapOf(
        "bank" to R.drawable.p_bank, "defence" to R.drawable.p_defence, "police" to R.drawable.p_police,
        "psu" to R.drawable.p_psu, "science" to R.drawable.p_science, "state" to R.drawable.p_state,
        "rail" to R.drawable.p_rail, "it" to R.drawable.p_it, "office" to R.drawable.p_office,
        "hero" to R.drawable.p_hero,
    )
    private const val KEEP_FULL = 3
    private val loaded = mutableStateMapOf<String, ImageBitmap>()
    private val full = ArrayDeque<String>()
    /** Board pictures that could not be fetched; the built-in photo stands in until the next try. */
    val failed = mutableStateMapOf<String, Boolean>()

    /** The photo if it is ready. A small copy stands in while the full one is read. */
    fun get(name: String, small: Boolean): ImageBitmap? = loaded[key(name, small)] ?: loaded[key(name, true)]

    private fun key(name: String, small: Boolean) =
        (if (name in ids || name.startsWith("http")) name else "office") + if (small) "-small" else ""

    suspend fun load(context: Context, name: String, small: Boolean) {
        val key = key(name, small)
        if (key in loaded) return
        val source = key.removeSuffix("-small")
        val file = if (source.startsWith("http")) Board.file(context, source) ?: run { failed[source] = true; return } else null
        val bitmap = withContext(Dispatchers.IO) {
            val how = BitmapFactory.Options().apply {
                // Half the width and height, two bytes a pixel: an eighth of the memory.
                if (small) { inSampleSize = 2; inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
            }
            (if (file != null) BitmapFactory.decodeFile(file.path, how)
            else BitmapFactory.decodeResource(context.resources, ids.getValue(source), how))?.asImageBitmap()?.also { it.prepareToDraw() }
        }
        if (bitmap == null) { // a broken download
            file?.delete()
            failed[source] = true
            return
        }
        loaded[key] = bitmap
        if (!small) {
            full.remove(key)
            full.addLast(key)
            while (full.size > KEEP_FULL) loaded.remove(full.removeFirst())
        }
    }

    /** Called when the app leaves the screen. */
    fun clear() {
        loaded.clear()
        full.clear()
        failed.clear()
    }
}

@Composable
fun Photo(topic: String, modifier: Modifier = Modifier, shade: Boolean = true, small: Boolean = false, pick: String? = null) {
    val context = LocalContext.current.applicationContext
    // A job shows its picture from the user's board, if there is one.
    val name = pick?.let { Board.pictureFor(it) }?.takeIf { it !in Photos.failed } ?: topic
    val bitmap = Photos.get(name, small)
    // Runs again if the photo was dropped while the app was away.
    LaunchedEffect(name, small, bitmap == null) { Photos.load(context, name, small) }
    Box(modifier.background(Color(0xFF7D918E))) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        // Pinned pictures can be very bright, so they are darkened more to keep the white text readable.
        val extra = if (name.startsWith("http")) .2f else 0f
        if (shade) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = .38f + extra), .4f to Color.Black.copy(alpha = .08f + extra), 1f to Color.Black.copy(alpha = .72f + extra))))
    }
}

/** White clock and battery icons while a dark photo sits under them. */
@Composable
fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = true }
    }
}

private class Petal(val x: Float, val y: Float, val size: Float, val speed: Int, val phase: Float)

private fun petals(count: Int) = Random(7).let { r ->
    List(count) { Petal(r.nextFloat(), r.nextFloat(), .6f + r.nextFloat(), 1 + r.nextInt(2), r.nextFloat() * 6.28f) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.petal(p: Petal, x: Float, y: Float, turn: Float, alpha: Float) {
    val w = 9f * density * p.size
    rotate(turn, Offset(x, y)) {
        drawOval(Pink.copy(alpha = alpha), Offset(x - w / 2, y - w / 4), Size(w, w / 2))
    }
}

/** Slow drifting petals, borrowed from the video. */
@Composable
fun DriftingPetals(modifier: Modifier = Modifier) {
    val list = remember { petals(22) }
    val time by rememberInfiniteTransition(label = "petals")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier.fillMaxSize()) {
        list.forEach {
            val y = ((it.y + time * it.speed) % 1f) * size.height
            val x = it.x * size.width + sin(time * 6.28f * it.speed + it.phase) * 24 * density
            petal(it, x, y, time * 360 * it.speed + it.phase * 57, .75f)
        }
    }
}

/** One shower of petals, shown when a job is marked applied. */
@Composable
fun PetalBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val list = remember(trigger) { petals(60) }
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(2200, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        list.forEach {
            val y = -it.y * size.height * .5f + t * size.height * (1.1f + it.size * .4f)
            val x = it.x * size.width + sin(t * 9 + it.phase) * 30 * density
            petal(it, x, y, t * 500 + it.phase * 57, 1f - t * t)
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

fun Job.dateText(): String = lastDate?.format(dayFormat)
    ?: if (datesPending) "Dates not announced yet" else "Date not given, check now"

fun Job.leftText(): String {
    val d = daysLeft() ?: return if (datesPending) "Coming soon" else "Check date"
    return when {
        d < 0 -> "Closed"
        d == 0L -> "Last day!"
        d == 1L -> "1 day left"
        else -> "$d days left"
    }
}

fun Context.openLink(url: String) {
    if (!url.startsWith("https://") && !url.startsWith("http://")) return
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show() }
}

fun Context.share(job: Job) {
    val text = "${job.title}\nLast date: ${job.dateText()}\n${job.notification.ifEmpty { job.url }}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, "Share job"))
}

fun Context.addToCalendar(job: Job) {
    val day = job.lastDate ?: return
    // All-day events are expressed in UTC.
    val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, "Last date to apply: ${job.title}")
        .putExtra(CalendarContract.Events.DESCRIPTION, job.apply.ifEmpty { job.url })
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 24 * 60 * 60 * 1000)
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
    runCatching { startActivity(intent) }
        .onFailure { Toast.makeText(this, "No calendar app found", Toast.LENGTH_SHORT).show() }
}
