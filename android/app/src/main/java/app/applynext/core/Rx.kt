package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Matcher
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

// Kotlin's own findAll and replace make a new matcher for every match, and on Android each one copies the
// whole text. On a long page that added up to hundreds of MB, so these two use a single matcher.

private class Hit(m: Matcher) : MatchResult {
    override val range = m.start() until m.end()
    override val value: String = m.group()
    override val groupValues = List(m.groupCount() + 1) { m.group(it) ?: "" }
    override val groups: MatchGroupCollection get() = throw UnsupportedOperationException()
    override fun next(): MatchResult? = throw UnsupportedOperationException()
}

/** Every match, in order. */
fun Regex.hits(input: String): List<MatchResult> {
    val m = toPattern().matcher(input)
    return buildList { while (m.find()) add(Hit(m)) }
}

/** The text with every match replaced. */
fun Regex.swap(input: String, with: (MatchResult) -> String): String {
    val m = toPattern().matcher(input)
    if (!m.find()) return input
    val out = StringBuilder(input.length)
    var done = 0
    do {
        out.append(input, done, m.start()).append(with(Hit(m)))
        done = m.end()
    } while (m.find())
    return out.append(input, done, input.length).toString()
}

fun String.has(pattern: String, flags: String = "i") = rx(pattern, flags).containsMatchIn(this)
fun String.find(pattern: String, flags: String = "i") = rx(pattern, flags).find(this)
fun String.sub(pattern: String, with: String, flags: String = "") = rx(pattern, flags).swap(this) { with }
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

fun unescape(s: String): String = if ('&' !in s) s else rx("&(#[xX]?[0-9a-fA-F]+|[A-Za-z][A-Za-z0-9]*);").swap(s) { m ->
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
