/** Where jobs come from: indgovtjobs first, FreeJobAlert for what it misses. */
package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

private const val FEED = "https://www.indgovtjobs.in/feeds/posts/default?alt=json&max-results="
private const val NEWEST = 1100 // about six months of posts
private const val EDITED = 300 // older posts that were edited lately, e.g. an extended last date
private const val NO_DATE_DAYS = 150L // keep posts without a last date this long

private fun get(url: String, agent: String): String {
    val con = URL(url).openConnection() as HttpURLConnection
    con.connectTimeout = 30_000
    con.readTimeout = 90_000
    con.setRequestProperty("User-Agent", agent)
    con.setRequestProperty("Accept-Encoding", "gzip")
    try {
        val raw = con.inputStream
        val input = if (con.contentEncoding == "gzip") GZIPInputStream(raw) else raw
        return input.bufferedReader().use { it.readText() }
    } finally {
        con.disconnect()
    }
}

private fun page(start: Int, size: Int, order: String): List<JSONObject> {
    var attempt = 0
    while (true) {
        try {
            // The site only compresses when the caller's name contains "gzip".
            val json = get("$FEED$size&start-index=$start$order", "Mozilla/5.0 (personal job filter) gzip")
            return JSONObject(json).getJSONObject("feed").optJSONArray("entry")?.objects() ?: emptyList()
        } catch (e: Exception) {
            if (++attempt == 3) throw e
            Thread.sleep(10_000)
        }
    }
}

private fun JSONObject.stampOf(key: String) = getJSONObject(key).getString("\$t")

private fun fetchAll(): List<JSONObject> {
    val entries = LinkedHashMap<String, JSONObject>()
    for ((wanted, order) in listOf(NEWEST to "", EDITED to "&orderby=updated")) {
        var start = 1
        while (start <= wanted) {
            val found = page(start, 100, order)
            if (found.isEmpty()) break
            found.forEach { entries[it.stampOf("id")] = it }
            start += found.size
            Thread.sleep(1000) // be gentle with the site
        }
    }
    return entries.values.toList()
}

/** Only posts added or edited on or after [since] (yyyy-mm-dd), to save phone data. */
private fun fetchChanged(since: String): List<JSONObject> {
    val out = mutableListOf<JSONObject>()
    var start = 1
    while (start <= NEWEST) {
        val found = page(start, 25, "&orderby=updated")
        out += found.filter { it.stampOf("updated").take(10) >= since }
        if (found.isEmpty() || found.last().stampOf("updated").take(10) < since) break
        start += found.size
        Thread.sleep(1000)
    }
    return out
}

// ---------- second source ----------

object SecondSource {
    const val SITE = "https://www.freejobalert.com/"
    /** The first page lists the whole site, every state included. The others hold the few jobs it leaves out. */
    val LISTS = listOf("latest-notifications", "psu-jobs", "government-jobs-without-exams", "female-government-jobs")

    // Below degree level, or a degree this profile cannot have.
    private const val GRADUATE = "graduat|bachelor|degree|b\\.?tech|\\bb\\.?e\\b|\\bmca\\b|\\bbca\\b|b\\.?sc"
    private const val TRAINEE_ONLY = "apprentic|\\bintern"
    // Open to all of India even when the name has a state in it, e.g. NIT Goa. UPSC is not a UP body.
    private const val CENTRAL = "\\b(UPSC|IIT|IIIT|NIT|IIM|IISER|AIIMS|ESIC|NIPER)\\b"
    private const val LOCAL =
        "district|collector|\\bdcpu\\b|\\bdhs\\b|zilla|zila|municipal|panchayat|anganwadi|\\b(TN|UP|MP|WB|HP|JK)[A-Z]*SC\\b|" +
        "arunachal|assam|bihar|chhattisgarh|\\bgoa\\b|gujarat|haryana|himachal|jharkhand|karnataka|kerala|madhya pradesh|" +
        "maharashtra|manipur|meghalaya|mizoram|nagaland|odisha|punjab(?! (national|and sind))|rajasthan|sikkim|tamil ?nadu|" +
        "telangana|tripura|uttar pradesh|uttarakhand|west bengal"

    private fun text(fragment: String) = unescape(fragment.sub("<[^>]+>", " ")).sub("\\s+", " ").strip_()

    /** Every piece from [open] to [close]. The full list is close to 2 MB, too long for one pattern to walk through. */
    private fun pieces(text: String, open: String, close: String): Sequence<String> = sequence {
        var at = text.indexOf(open)
        while (at >= 0) {
            val end = text.indexOf(close, at)
            if (end < 0) break
            yield(text.substring(at, end + close.length))
            at = text.indexOf(open, end)
        }
    }

    /** The job rows of one list page, read by column name. */
    fun rows(page: String): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        for (table in pieces(page, "<table", "</table>")) {
            val heads = rx("<th\\b[^>]*>(.*?)</th>", "s").hits(table.substringBefore("<td")).map { text(it.groupValues[1]).lowercase() }.toList()
            if ("last date" !in heads) continue
            for (row in pieces(table, "<tr", "</tr>")) {
                val cells = rx("<td[^>]*>(.*?)</td>", "s").hits(row).map { it.groupValues[1] }.toList()
                val link = row.find("href=\"(${SITE}articles/[^\"]+?-(\\d+))\"", "")
                if (cells.size < heads.size || link == null) continue
                val value = heads.zip(cells.map(::text)).toMap()
                val date = value.getValue("last date").find("(\\d\\d)[-/](\\d\\d)[-/](\\d{4})", "")
                out += JSONObject()
                    .put("id", "fja-" + link.groupValues[2])
                    .put("url", link.groupValues[1])
                    .put("post", value["exam / post name"]?.ifEmpty { null } ?: value["post name"] ?: "")
                    .put("board", value["recruitment board"]?.ifEmpty { null } ?: value["job title"] ?: "")
                    .put("qualification", value["qualification"] ?: "")
                    .put("last_date", date?.destructured?.let { (d, m, y) -> "$y-$m-$d" } ?: JSONObject.NULL)
            }
        }
        return out
    }

    private const val SCHOOL = "10th|12th|matric|sslc|\\biti\\b|intermediate|10\\+2|diploma|high school|higher secondary|8th"

    /** District and other-state listings are left out; my own state's are kept. */
    private fun elsewhere(board: String, me: Person): Boolean {
        if (board.has(CENTRAL)) return false
        val mine = me.home ?: return board.has(LOCAL)
        return board.sub(mine.own, " ", "i").has(LOCAL)
    }

    private fun levelFits(qualification: String, me: Person) = when {
        qualification.isEmpty() -> true // not listed, so the job page has to tell
        me.below -> qualification.has(SCHOOL)
        else -> qualification.has(GRADUATE) || me.showLower && qualification.has(SCHOOL)
    }

    fun wanted(row: JSONObject, today: LocalDate, me: Person): Boolean =
        levelFits(row.text("qualification"), me) && !row.text("post").has(TRAINEE_ONLY) && !elsewhere(row.text("board"), me) &&
            !(row.text("last_date").isNotEmpty() && row.text("last_date") < today.toString())

    /** One job page, turned into the same kind of post the main source produces. */
    fun read(row: JSONObject, page: String): JSONObject? {
        val title = page.find("<h1[^>]*>(.*?)</h1>", "s")
        val start = page.indexOf("entry-content")
        if (title == null || start < 0) return null
        val end = page.indexOf("</article>", start)
        var body = page.substring(page.indexOf('>', start) + 1, if (end > 0) end else page.length)
        body = body.sub("<(script|style)\\b.*?</\\1>", "", "is")
        // "Official Notification | Click here": the link gets the label
        body = rx("<tr[^>]*>.*?</tr>", "s").swap(body) { tr ->
            val first = tr.value.find("<t[dh][^>]*>(.*?)</t[dh]>", "s")
            if (first == null || "<a " in first.groupValues[1]) tr.value
            else rx("(<a\\b[^>]*>)\\s*(?:<[^>]+>)*\\s*(click here|download|view|apply here)[^<]*", "i")
                .swap(tr.value) { it.groupValues[1] + text(first.groupValues[1]) }
        }
        body = body.sub("<a\\b[^>]*href=\"[^\"]*(freejobalert\\.com|whatsapp|instagram|t\\.me/|telegram|google\\.com)[^\"]*\"[^>]*>.*?</a>", "", "is")
        fun wrap(s: String) = JSONObject().put("\$t", s)
        fun parse(content: String) = parsePost(
            JSONObject()
                .put("id", wrap(row.getString("id")))
                .put("title", wrap(title.groupValues[1]))
                .put("content", wrap(content))
                .put("published", wrap(page.find("\"datePublished\"\\s*:\\s*\"([^\"]+)\"", "")?.groupValues?.get(1) ?: LocalDate.now().toString()))
                .put("updated", wrap(page.find("\"dateModified\"\\s*:\\s*\"([^\"]+)\"", "")?.groupValues?.get(1) ?: ""))
                .put("link", JSONArray().put(JSONObject().put("rel", "alternate").put("href", row.getString("url"))))
        )
        // Some pages never name the post in a table; the list does.
        val post = parse(body)
            ?: parse("<table><tr><td>Post Name</td><td>${row.text("post")}</td></tr></table>$body") ?: return null
        if (row.text("last_date").isNotEmpty()) post.put("last_date", row.text("last_date"))
        if (post.text("qualification").isEmpty()) post.put("qualification", row.text("qualification"))
        if (post.text("posts").isEmpty()) post.put("posts", row.text("post"))
        return post
    }

    /**
     * Opens every listed job that could suit [me] and is not in [known], newest first. [save] gets each small batch
     * as soon as it is read, so a phone that stops the app halfway loses nothing: the next run carries on.
     * Returns false if the site could not be read to the end.
     */
    fun fetch(known: Set<String>, today: LocalDate, me: Person, save: (posts: List<JSONObject>, unreadable: List<String>) -> Unit): Boolean {
        val pool = Executors.newFixedThreadPool(4)
        try {
            fun open(urls: List<String>) = pool.invokeAll(urls.map { url ->
                Callable {
                    try {
                        get(url, "Mozilla/5.0 (personal job filter)")
                    } catch (e: IOException) {
                        println("could not open $url $e")
                        ""
                    }
                }
            }).map { it.get() }

            val found = LinkedHashMap<String, JSONObject>()
            for ((n, list) in LISTS.withIndex()) {
                val rows = rows(open(listOf("$SITE$list/")).first())
                if (n == 0 && rows.isEmpty()) return false
                for (row in rows) if (row.getString("id") !in known && wanted(row, today, me)) found.putIfAbsent(row.getString("id"), row)
            }
            val newest = found.values.sortedByDescending { it.getString("id").removePrefix("fja-").toLongOrNull() ?: 0 }
            for (batch in newest.chunked(BATCH)) {
                val pages = open(batch.map { it.getString("url") })
                if (pages.all { it.isEmpty() } && batch.size > 3) return false // connection lost
                val posts = mutableListOf<JSONObject>()
                val unreadable = mutableListOf<String>()
                for ((row, page) in batch.zip(pages)) {
                    if (page.isEmpty()) continue // try again next time
                    val post = runCatching { read(row, page) }.onFailure { println("could not read ${row.getString("url")} $it") }.getOrNull()
                    if (post != null) posts += post else unreadable += row.getString("id")
                }
                save(posts, unreadable)
            }
            return true
        } finally {
            pool.shutdown()
        }
    }

    private const val BATCH = 24

    private val GENERIC = ("recruitment apply online posts post for of the and notification vacancy vacancies form last date " +
        "various out new grade officer assistant").split(" ").toSet()

    private fun words(post: JSONObject) =
        rx("[a-z]{2,}").hits(post.text("title").lowercase()).map { it.value }.filter { it !in GENERIC }.toSet()

    private fun count(post: JSONObject) = post.text("vacancies").find("\\d[\\d,]*", "")?.value?.replace(",", "")?.toLongOrNull()

    /** Tells whether the main source already has a post. When unsure, both are kept. */
    fun repeats(main: List<JSONObject>): (JSONObject) -> Boolean {
        val seen = main.map { Triple(words(it), count(it), it.text("last_date")) }
        return { post ->
            val words = words(post)
            val count = count(post)
            val last = post.text("last_date")
            seen.any { (w, c, d) ->
                val shared = words.intersect(w).size
                shared > 0 && count != null && count != 0L && count == c && (count > 1 || last == d) ||
                    shared >= 2 && last.isNotEmpty() && last == d && !(count != null && count != 0L && c != null && c != 0L)
            }
        }
    }
}

// ---------- keeping the saved list up to date ----------

private fun expired(post: JSONObject, today: LocalDate): Boolean {
    val last = post.text("last_date")
    if (last.isNotEmpty()) return last < today.toString()
    return ChronoUnit.DAYS.between(LocalDate.parse(post.getString("published").take(10)), today) > NO_DATE_DAYS
}

private const val SECOND_EVERY_HOURS = 2L
private const val SHOW_EVERY = 10 // batches between two updates of the screen

/** Jobs from the second source, one per line, so they never have to be in memory all at once. */
fun extraFile(path: File) = File(path.path + ".extra")

private inline fun eachExtra(path: File, use: (line: String, post: JSONObject) -> Unit) {
    val file = extraFile(path)
    if (!file.exists()) return
    file.bufferedReader().use { reader ->
        while (true) {
            val line = reader.readLine() ?: break
            // A line cut short because the app was stopped while writing is skipped, and its job is read again.
            val post = if (line.isEmpty()) null else runCatching { JSONObject(line) }.getOrNull()
            if (post != null) use(line, post)
        }
    }
}

private fun replace(path: File, write: (File) -> Unit) {
    val tmp = File(path.path + ".tmp")
    write(tmp)
    if (!tmp.renameTo(path)) throw IOException("Could not save the job list") // never leaves a half-written file
}

/** Adds FreeJobAlert jobs. A failure here never stops the main refresh. Returns false if some are still to be read. */
private fun addSecondSource(path: File, today: LocalDate, me: Person, force: Boolean, onPart: () -> Unit): Boolean {
    val stateFile = File(path.path + ".fja")
    val file = extraFile(path)
    val now = LocalDateTime.now()
    var state = runCatching { JSONObject(stateFile.readText()) }.getOrDefault(JSONObject())
    if (state.text("who") != me.searchKey) { // a different qualification or state: start again
        file.delete()
        state = JSONObject()
    }
    val skip = (state.optJSONArray("skip")?.strings() ?: emptyList()).toMutableList()
    val at = state.text("at")
    if (!force && file.exists() && at.isNotEmpty() && ChronoUnit.HOURS.between(LocalDateTime.parse(at), now) < SECOND_EVERY_HOURS) return true
    fun remember(at: String) = replace(stateFile) {
        it.writeText(JSONObject().put("who", me.searchKey).put("at", at).put("skip", JSONArray(skip.takeLast(500))).toString())
    }
    try {
        val have = HashSet<String>()
        replace(file) { tmp -> // leaves out closed jobs
            tmp.bufferedWriter().use { out ->
                eachExtra(path) { line, post -> if (!expired(post, today) && have.add(post.getString("id"))) out.append(line).append('\n') }
            }
        }
        remember("")
        var batches = 0
        val done = SecondSource.fetch(have + skip, today, me) { posts, unreadable ->
            if (posts.isNotEmpty()) file.appendText(posts.joinToString("\n", "\n", "\n"))
            if (unreadable.isNotEmpty()) { skip += unreadable; remember("") }
            if (batches++ % SHOW_EVERY == 0) onPart()
        }
        if (done) remember(now.toString())
        return done
    } catch (e: Exception) {
        println("second source failed: $e")
        return false
    }
}

private val saving = Any()

/**
 * Fetches posts and keeps the readable, still-open ones. With posts already saved,
 * only what changed since the newest of them is fetched. Without a [profile] only the main source is read.
 * [force] reads the second source even if that was done a short while ago. [onPart] runs whenever there is more to show.
 * Returns false if the second source could not be read to the end.
 */
fun download(path: File, profile: JSONObject?, force: Boolean = false, onPart: () -> Unit = {}): Boolean = synchronized(saving) {
    val today = LocalDate.now()
    val posts = LinkedHashMap<String, JSONObject>()
    // Older versions kept the second source's jobs in here too.
    runCatching { JSONArray(path.readText()).objects() }.getOrDefault(emptyList())
        .filter { !it.getString("id").startsWith("fja-") }.forEach { posts[it.getString("id")] = it }
    val entries = if (posts.isNotEmpty()) {
        fetchChanged(LocalDate.parse(posts.values.maxOf { it.getString("published").take(10) }).minusDays(2).toString())
    } else fetchAll().ifEmpty { throw IOException("The site returned no posts") }
    for (entry in entries) { // one odd post must not stop the refresh
        runCatching { parsePost(entry)?.let { posts[it.getString("id")] = it } }.onFailure { println("could not read a post: $it") }
    }
    val kept = posts.values.filter { !expired(it, today) }.sortedByDescending { it.getString("published") }
    replace(path) { it.writeText(JSONArray(kept).toString()) }
    profile == null || addSecondSource(path, today, Person(profile), force, onPart)
}

// ---------- judging ----------

private val PHOTO_RULES = listOf(
    "defence" to "army|navy|air force|coast guard|defence|drdo|\\bcds\\b|\\bnda\\b|afcat|rifles|\\bitbp|\\bbsf|cisf|ordnance",
    "science" to "isro|barc|csir|icar|icmr|scientist|research|space|atomic|\\basrb\\b|iiap|npl",
    "rail" to "railway|\\brrb\\b|metro|rail\\b|konkan|ircon|rites|ncrtc|dmrc",
    "bank" to "bank|\\brbi\\b|nabard|\\bsbi\\b|ibps|insurance|\\blic\\b|uiic|nicl",
    "police" to "police|constable|warder|fireman|prosecut|court",
    "psu" to "bhel|ntpc|nhpc|ongc|iocl|oil|gail|power|steel|coal|nmdc|\\bbel\\b|\\bhal\\b|limited|corporation|port",
    "it" to "computer|software|\\bit\\b|information tech|nic\\b|nielit|cyber|data entry|c-?dac",
    "state" to "psc|state|andhra|district|panchayat|teacher|university|school",
)

fun photo(job: JSONObject, computers: Boolean = true): String {
    val text = "${job.text("title")} ${job.text("org")}".lowercase()
    return PHOTO_RULES.firstOrNull { text.has(it.second, "") }?.first ?: if (computers && job.getBoolean("it")) "it" else "office"
}

/**
 * Checks the saved posts against the profile. Works offline. An answer in [before] is used again when neither
 * the post, the profile nor the app's [version] changed, because checking a post is the slow part.
 */
fun judgeAll(path: File, profile: JSONObject, before: JSONArray? = null, version: String = ""): JSONArray {
    val today = LocalDate.now()
    val main = JSONArray(path.readText()).objects().filter { !it.getString("id").startsWith("fja-") }
    val repeats = SecondSource.repeats(main)
    val mine = variants(profile)
    val computers = mine.any { Person(it).csit }
    val old = HashMap<String, JSONObject>()
    before?.objects()?.forEach { old[it.text("key")] = it }
    val base = "$version|${profile.toString().hashCode()}"
    val out = JSONArray()
    val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
    val waiting = mutableListOf<Callable<JSONObject?>>()
    fun finish() {
        pool.invokeAll(waiting).forEach { job -> job.get()?.let(out::put) }
        waiting.clear()
    }
    fun add(text: String, post: JSONObject) {
        if (expired(post, today)) return
        // Without a last date, age and experience are counted up to today.
        val key = "${post.getString("id")}|${text.hashCode()}|$base|${if (post.text("last_date").isEmpty()) today else ""}"
        waiting += Callable {
            old[key] ?: runCatching { judgeFor(post, mine, today).let { it.put("photo", photo(it, computers)).put("key", key) } }
                .onFailure { println("could not judge: ${post.text("title")} $it") }.getOrNull()
        }
        if (waiting.size >= 100) finish()
    }
    try {
        main.forEach { add(it.toString(), it) }
        val seen = HashSet<String>()
        eachExtra(path) { line, post -> if (seen.add(post.getString("id")) && !repeats(post)) add(line, post) }
        finish()
    } finally {
        pool.shutdown()
    }
    return out
}

// ---------- the official notice ----------

private val TOPICS = listOf(
    "Syllabus" to "syllabus",
    "Exam pattern" to "(scheme|pattern) of (the )?(exam|test|online|written)|exam(ination)? (pattern|scheme)",
    "Exam centres" to "(exam\\w*|test) (cent(re|er)s?|cit(y|ies))",
    "Selection" to "selection (process|procedure)|mode of selection",
    "Important dates" to "important dates|schedule of",
    "How to apply" to "how to apply",
)

/** Which pages of the notice mention each topic. [texts] has one entry per page; page numbers start at 1. */
fun topicPages(texts: List<String>): JSONObject {
    val topics = JSONArray()
    for ((name, rule) in TOPICS) {
        val pages = texts.indices.filter { texts[it].sub("\\s+", " ").has(rule) }.map { it + 1 }
        if (pages.isNotEmpty()) topics.put(JSONObject().put("topic", name).put("pages", JSONArray(pages.take(6))))
    }
    val readable = texts.sumOf { it.length } > 200 * maxOf(1, texts.size)
    return JSONObject().put("readable", readable).put("topics", topics)
}
