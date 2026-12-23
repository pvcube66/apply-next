package app.applynext

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import app.applynext.core.extraFile
import app.applynext.core.judgeAll
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class Role(val name: String, val status: String, val reasons: List<String>, val good: List<String>, val requirement: String)

data class Job(
    val id: String, val title: String, val url: String, val status: String, val isIt: Boolean, val photo: String,
    val lastDate: LocalDate?, val datesPending: Boolean, val org: String, val vacancies: String, val salary: String,
    val fee: String, val selection: String, val location: String, val age: String, val examInfo: String,
    val feeInfo: String, val physicalInfo: String, val notification: String, val apply: String,
    val roles: List<Role>, val raw: String,
    val contract: Boolean, val links: List<Pair<String, String>>, val datesInfo: String, val patternInfo: String, val centresInfo: String,
    /** What the rules said. [status] differs once the user has moved the job. */
    val appStatus: String = status,
) {
    fun daysLeft(today: LocalDate = LocalDate.now()): Long? = lastDate?.let { ChronoUnit.DAYS.between(today, it) }
    /** The blog headline without the "Recruitment 2026 - Apply Online for..." tail. */
    val name: String = title.split(TAIL)[0].replace(YEAR, "").trim().ifEmpty { title }
    val posts: Int? = NUMBER.find(vacancies)?.value?.replace(",", "")?.toIntOrNull()
    val closed get() = (daysLeft() ?: 0L) < 0
    val myRoles get() = roles.filter { it.status == appStatus }
    /** The user's own answer ("yes" or "no") wins over the rules; null goes back to theirs. */
    fun moved(to: String?) = copy(status = to ?: appStatus)

    companion object {
        private val TAIL = Regex("\\s+(Recruitment|Notification|Vacancy|Vacancies)\\b", RegexOption.IGNORE_CASE)
        private val YEAR = Regex("\\s+20\\d\\d(-\\d\\d)?$")
        private val NUMBER = Regex("\\d[\\d,]*")

        private fun JSONArray?.strings() = if (this == null) emptyList() else List(length()) { getString(it) }
        private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)

        fun from(o: JSONObject): Job {
            val verdicts = o.getJSONArray("verdicts")
            return Job(
                id = o.getString("id"), title = o.getString("title"), url = o.text("url"), status = o.getString("status"),
                isIt = o.optBoolean("it"), photo = o.text("photo"),
                lastDate = o.text("last_date").takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                datesPending = o.optBoolean("dates_pending"), org = o.text("org"), vacancies = o.text("vacancies"),
                salary = o.text("salary"), fee = o.text("fee"), selection = o.text("selection"), location = o.text("location"),
                age = o.text("age"), examInfo = o.text("exam_info"), feeInfo = o.text("fee_info"),
                physicalInfo = o.text("physical_info"), notification = o.text("notification"), apply = o.text("apply"),
                roles = List(verdicts.length()) {
                    val v = verdicts.getJSONObject(it)
                    Role(v.text("role"), v.text("status"), v.optJSONArray("reasons").strings(),
                        v.optJSONArray("good").strings(), v.text("requirement"))
                },
                raw = o.toString(), contract = o.optBoolean("contract"),
                links = o.optJSONArray("links").let { a ->
                    List(a?.length() ?: 0) { a!!.getJSONArray(it).let { l -> l.getString(0) to l.getString(1) } }
                },
                datesInfo = o.text("dates_info"), patternInfo = o.text("pattern_info"), centresInfo = o.text("centres_info"),
            )
        }

        fun list(json: String): List<Job> {
            val a = JSONArray(json)
            return List(a.length()) { from(a.getJSONObject(it)) }
        }
    }
}

enum class Mark(val label: String) { INTERESTED("Interested"), PREPARING("Preparing"), APPLIED("Applied"), SKIP("Hide") }

/** Everything the user typed or tapped. Stays on the phone. */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("apply-next", Context.MODE_PRIVATE)

    /** A local profile.json, if one was packed in while building, overlaid with what was typed in the app. */
    fun profile(): JSONObject {
        val merged = runCatching { JSONObject(app.assets.open("profile.json").bufferedReader().use { it.readText() }) }
            .getOrDefault(JSONObject())
        prefs.getString("profile", null)?.let { saved ->
            val o = JSONObject(saved)
            for (key in o.keys()) merged.put(key, o.get(key))
        }
        if (!merged.has("category")) merged.put("category", "General")
        return merged
    }

    /** Enough is known to match jobs. */
    val described: Boolean get() = profile().run { has("dob") && has("level") && has("degree_completed") }

    fun saveProfile(p: JSONObject) = prefs.edit().putString("profile", p.toString()).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit().putBoolean("onboarded", v).apply()

    /** What the saved results were worked out from. */
    var judgedKey: String
        get() = prefs.getString("judgedKey", "")!!
        set(v) = prefs.edit().putString("judgedKey", v).apply()

    /** Newest change on the site that the background check has handled. */
    var siteStamp: String
        get() = prefs.getString("siteStamp", "")!!
        set(v) = prefs.edit().putString("siteStamp", v).apply()

    var lastCheck: Long
        get() = prefs.getLong("lastCheck", 0)
        set(v) = prefs.edit().putLong("lastCheck", v).apply()

    /** Day on which the last-date reminder was shown, so it comes once a day. */
    var remindedOn: String
        get() = prefs.getString("remindedOn", "")!!
        set(v) = prefs.edit().putString("remindedOn", v).apply()

    var lastRefresh: Long
        get() = prefs.getLong("lastRefresh", 0)
        set(v) = prefs.edit().putLong("lastRefresh", v).apply()

    fun marks(): Map<String, Mark> {
        val o = JSONObject(prefs.getString("marks", "{}")!!)
        return o.keys().asSequence().mapNotNull { k -> Mark.entries.find { it.name == o.getString(k) }?.let { k to it } }.toMap()
    }

    /** Marked jobs keep a copy, so an applied job stays in "My list" after it closes. */
    fun kept(): List<Job> {
        val o = JSONObject(prefs.getString("kept", "{}")!!)
        val moves = moves()
        return o.keys().asSequence()
            .mapNotNull { runCatching { Job.from(JSONObject(o.getString(it))).let { j -> j.moved(moves[j.id]) } }.getOrNull() }.toList()
    }

    fun setMark(job: Job, mark: Mark?) {
        val marks = JSONObject(prefs.getString("marks", "{}")!!)
        val kept = JSONObject(prefs.getString("kept", "{}")!!)
        if (mark == null) { marks.remove(job.id); kept.remove(job.id) }
        else { marks.put(job.id, mark.name); kept.put(job.id, job.raw) }
        prefs.edit().putString("marks", marks.toString()).putString("kept", kept.toString()).apply()
    }

    /** Jobs the user moved because the rules got them wrong: job id to "yes" or "no". */
    fun moves(): Map<String, String> {
        val o = JSONObject(prefs.getString("moves", "{}")!!)
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun setMove(id: String, to: String?) {
        val o = JSONObject(prefs.getString("moves", "{}")!!)
        if (to == null) o.remove(id) else o.put(id, to)
        prefs.edit().putString("moves", o.toString()).apply()
    }

    fun note(id: String): String = prefs.getString("note-$id", "")!!
    fun setNote(id: String, text: String) = prefs.edit().putString("note-$id", text).apply()

    fun ticked(): Set<String> = prefs.getStringSet("docs", emptySet())!!.toSet()
    fun setTicked(v: Set<String>) = prefs.edit().putStringSet("docs", v).apply()

    var seen: Set<String>
        get() = prefs.getStringSet("seen", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("seen", v).apply()
}

object Repo {
    private val lock = Mutex()

    private fun posts(c: Context) = File(c.filesDir, "posts.json")
    private fun judged(c: Context) = File(c.filesDir, "judged.json")

    private fun seed(c: Context) {
        val f = posts(c)
        // An app update brings a newer list with more details, so it replaces the older saved one.
        if (f.exists() && f.lastModified() >= c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime) return
        val packed = runCatching { c.assets.open("seed.json") }.getOrNull() ?: return // built without a starting list
        val tmp = File(c.filesDir, "seed.tmp")
        packed.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        tmp.renameTo(f)
        Store(c).lastRefresh = 0 // the packed list is only a start, so look for newer jobs
    }

    // The saved list is turned into objects once, not again for every reader.
    private var read: Pair<String, List<Job>>? = null

    @Synchronized
    private fun saved(c: Context): List<Job> {
        val file = judged(c)
        val stamp = "${file.lastModified()}-${file.length()}"
        read?.let { (at, jobs) -> if (at == stamp) return jobs }
        return Job.list(file.readText()).also { read = stamp to it }
    }

    /**
     * Reading and checking jobs leaves a lot of throwaway data behind. The collector keeps that
     * memory reserved unless asked, so this hands it back once the work is done.
     */
    fun tidy() = Runtime.getRuntime().gc()

    private fun withMoves(c: Context, jobs: List<Job>): List<Job> {
        val moves = Store(c).moves()
        return jobs.map { it.moved(moves[it.id]) }
    }

    /** Last result, so the app opens instantly. */
    suspend fun cached(c: Context): List<Job> = withContext(Dispatchers.IO) {
        runCatching { withMoves(c, saved(c)) }.getOrDefault(emptyList())
    }

    suspend fun judge(c: Context): List<Job> = withContext(Dispatchers.IO) { lock.withLock { judgeNow(c) } }

    /** Only while holding [lock]. */
    private fun judgeNow(c: Context): List<Job> {
        seed(c)
        val store = Store(c)
        if (!store.described || !posts(c).exists()) return emptyList()
        val profile = store.profile().toString()
        val version = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime.toString()
        val extra = extraFile(posts(c))
        // Going through the jobs takes a while, so it runs only when something it depends on changed.
        val key = "${posts(c).lastModified()}|${extra.lastModified()}|${extra.length()}|${LocalDate.now()}|${profile.hashCode()}|$version"
        if (key != store.judgedKey || !judged(c).exists()) {
            val before = runCatching { JSONArray(judged(c).readText()) }.getOrNull()
            val tmp = File(c.filesDir, "judged.tmp")
            tmp.writeText(judgeAll(posts(c), JSONObject(profile), before, version).toString())
            tmp.renameTo(judged(c))
            store.judgedKey = key
            read = null
        }
        return withMoves(c, saved(c))
    }

    private const val NEWEST = "https://www.indgovtjobs.in/feeds/posts/summary?alt=json&max-results=1&orderby=updated"

    /** When the site last changed. A few kilobytes, and nothing else is loaded. */
    suspend fun siteStamp(): String = withContext(Dispatchers.IO) {
        val con = URL(NEWEST).openConnection() as HttpURLConnection
        con.connectTimeout = 20_000
        con.readTimeout = 20_000
        // Android unpacks the compressed reply itself; the site wants "gzip" in the name too.
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (personal job filter) gzip")
        JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            .getJSONObject("feed").getJSONArray("entry").getJSONObject(0).getJSONObject("updated").getString("\$t")
    }

    /** Old downloaded notices are removed so the app does not keep growing. */
    fun cleanUp(c: Context) {
        val old = System.currentTimeMillis() - 14L * 24 * 60 * 60 * 1000
        c.cacheDir.listFiles()?.filter { it.name.startsWith("notice-") && it.lastModified() < old }?.forEach { it.delete() }
    }

    /** [force]: the user asked, so every source is read now. [onPart] gets the jobs found so far during a long download. */
    suspend fun download(c: Context, force: Boolean = false, onPart: (List<Job>) -> Unit = {}) = withContext(Dispatchers.IO) {
        lock.withLock {
            seed(c)
            val all = app.applynext.core.download(posts(c), Store(c).profile(), force) { onPart(judgeNow(c)) }
            if (all) Store(c).lastRefresh = System.currentTimeMillis() // otherwise the next check carries on
        }
    }
}
