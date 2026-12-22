package app.applynext

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pictures from the user's own public Pinterest board, read from the feed Pinterest offers for every board.
 * Each picture is downloaded once and kept on the phone. Without a board the built-in photos are used.
 */
object Board {
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val LARGEST = 4 * 1024 * 1024

    var link by mutableStateOf(""); private set
    var pictures by mutableStateOf(emptyList<String>()); private set

    private fun prefs(c: Context) = c.getSharedPreferences("board", Context.MODE_PRIVATE)
    private fun folder(c: Context) = File(c.filesDir, "pins")

    fun start(c: Context) {
        link = prefs(c).getString("link", "")!!
        pictures = prefs(c).getString("pictures", "")!!.lines().filter { it.isNotEmpty() }
    }

    /** The same job always gets the same picture. */
    fun pictureFor(id: String): String? = pictures.takeIf { it.isNotEmpty() }?.let { it[Math.floorMod(id.hashCode(), it.size)] }

    /** The feed of a board (or of a whole profile) link, or null if it is neither. */
    fun feed(link: String): String? {
        val parts = Regex("pinterest\\.[a-z.]+/([^?#\\s]+)", RegexOption.IGNORE_CASE).find(link)?.groupValues?.get(1)
            ?.split('/')?.filter { it.isNotEmpty() } ?: return null
        val user = parts.firstOrNull()?.removeSuffix(".rss") ?: return null
        if (user in setOf("pin", "search", "ideas", "today")) return null
        val board = parts.getOrNull(1)?.removeSuffix(".rss")
        return "https://www.pinterest.com/$user/" + if (board == null || board.startsWith("_")) "feed.rss" else "$board.rss"
    }

    /** The picture addresses in a feed, at a size that fills a phone screen. */
    fun picturesIn(xml: String): List<String> =
        Regex("https://i\\.pinimg\\.com/236x/[^\"&<\\s]+\\.(?:jpg|png|webp)").findAll(xml)
            .map { it.value.replace("/236x/", "/736x/") }.distinct().toList()

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Mozilla/5.0 (picture reader)")
    }

    /** Saves [newLink] and reads it. Returns what to tell the user. */
    suspend fun use(c: Context, newLink: String): String = withContext(Dispatchers.IO) {
        var typed = newLink.trim()
        // A pin.it short link only says where the board really is once it is followed.
        if ("pin.it/" in typed) typed = runCatching {
            open(typed.substring(typed.indexOf("pin.it/")).let { "https://$it" }).run { responseCode; url.toString().also { disconnect() } }
        }.getOrDefault(typed)
        if (feed(typed) == null) return@withContext "That does not look like a Pinterest board link."
        val found = runCatching { read(typed) }.getOrElse { return@withContext "Could not reach that board. Check the link and your internet." }
        if (found.isEmpty()) return@withContext "No pictures there. The board must be public."
        save(c, typed, found)
        "Using ${found.size} pictures from your board."
    }

    fun remove(c: Context) = save(c, "", emptyList())

    /** Picks up new pins, at most once a day. */
    suspend fun refresh(c: Context) = withContext(Dispatchers.IO) {
        if (link.isEmpty() || System.currentTimeMillis() - prefs(c).getLong("at", 0) < DAY) return@withContext
        runCatching { read(link) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { save(c, link, it) }
    }

    private fun read(link: String) = picturesIn(open(feed(link)!!).inputStream.bufferedReader().use { it.readText() })

    private fun save(c: Context, newLink: String, found: List<String>) {
        prefs(c).edit().putString("link", newLink).putString("pictures", found.joinToString("\n"))
            .putLong("at", System.currentTimeMillis()).apply()
        val wanted = found.map { it.substringAfterLast('/') }.toSet()
        folder(c).listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() } // unpinned pictures
        link = newLink
        pictures = found
    }

    /** The picture on the phone, downloading it the first time. Null if that is not possible right now. */
    suspend fun file(c: Context, url: String): File? = withContext(Dispatchers.IO) {
        val file = File(folder(c), url.substringAfterLast('/'))
        if (file.exists()) return@withContext file
        runCatching {
            folder(c).mkdirs()
            val part = File.createTempFile("pin", null, c.cacheDir)
            open(url).inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.length() in 1..LARGEST) { "not a picture" }
            check(part.renameTo(file))
            file
        }.getOrNull()
    }
}
