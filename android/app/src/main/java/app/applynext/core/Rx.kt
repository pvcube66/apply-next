package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern

/** Android's regex engine already understands every alphabet and rejects the flag a desktop JVM needs for it. */
private val EXTRA = if (System.getProperty("java.vm.name") == "Dalvik") 0 else Pattern.UNICODE_CHARACTER_CLASS
private val cache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

/** [flags]: i = ignore case, s = dot also matches line breaks. */
fun rx(pattern: String, flags: String = ""): Regex = cache.getOrPut("$flags/$pattern") {
    var f = EXTRA or Pattern.UNIX_LINES
    if ('i' in flags) f = f or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
    if ('s' in flags) f = f or Pattern.DOTALL
    // A "word character" means a letter, digit or underscore. Without this, the invisible
    // marks inside emoji count as letters and stay stuck to role names.
    val exact = pattern.replace("\\w", "[\\p{L}\\p{N}_]").replace("\\W", "[^\\p{L}\\p{N}_]")
    Pattern.compile(exact, f).toRegex()
}

fun String.has(pattern: String, flags: String = "i") = rx(pattern, flags).containsMatchIn(this)
fun String.find(pattern: String, flags: String = "i") = rx(pattern, flags).find(this)
fun String.sub(pattern: String, with: String, flags: String = "") = rx(pattern, flags).replace(this) { with }
fun String.splitBy(pattern: String) = rx(pattern).split(this)

private fun blank(c: Char) = Character.isWhitespace(c) || Character.isSpaceChar(c)
fun String.strip_() = trim(::blank)

/** Length and cutting by character, so an emoji is never split in half. */
val String.chars get() = codePointCount(0, length)
fun String.first_(n: Int) = if (chars <= n) this else substring(0, offsetByCodePoints(0, n))

private val ENTITIES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00a0", "ndash" to "–",
    "mdash" to "—", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "hellip" to "…", "bull" to "•",
    "middot" to "·", "times" to "×", "rarr" to "→", "rsaquo" to "›", "lsaquo" to "‹", "deg" to "°", "frac12" to "½",
)

fun unescape(s: String): String = if ('&' !in s) s else rx("&(#[xX]?[0-9a-fA-F]+|[A-Za-z][A-Za-z0-9]*);").replace(s) { m ->
    val e = m.groupValues[1]
    if (e[0] != '#') ENTITIES[e] ?: m.value
    else {
        val hex = e.length > 1 && e[1].lowercaseChar() == 'x'
        val code = e.substring(if (hex) 2 else 1).toIntOrNull(if (hex) 16 else 10)
        if (code == null || !Character.isValidCodePoint(code)) m.value else String(Character.toChars(code))
    }
}

fun JSONObject.text(key: String): String = if (isNull(key)) "" else getString(key)
fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
