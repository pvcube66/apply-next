/** Someone with several degrees or branches: each is judged on its own, and the best answer for a role wins. */
package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

private fun JSONObject.list(key: String): List<String> =
    optJSONArray(key)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()

/** The degrees held. Below degree level the qualification is the level itself. */
fun coursesOf(profile: JSONObject): List<String> {
    val me = Person(profile)
    return if (me.below) listOf(me.level) else profile.list("courses").ifEmpty { listOf(me.course) }
}

/** The branches picked for one of those degrees. */
fun branchesOf(profile: JSONObject, course: String): List<String> {
    val saved = profile.optJSONObject("branches")?.list(course).orEmpty()
    // A profile saved before several could be picked has a single "branch", which belongs to its first degree.
    return saved.ifEmpty { if (course == coursesOf(profile).first()) listOfNotNull(profile.text("branch").ifEmpty { null }) else emptyList() }
}

/** One single-qualification profile for every degree and branch held. */
fun variants(profile: JSONObject): List<JSONObject> {
    val level = Person(profile).level
    fun copy() = JSONObject(profile.toString()).apply { remove("courses"); remove("branches") }
    if (level == "10th" || level == "12th") return listOf(copy())
    return coursesOf(profile).flatMap { course ->
        val branches = if (needsBranch(level, course)) branchesOf(profile, course).ifEmpty { listOf("") } else listOf("")
        branches.map { copy().put("course", course).put("branch", it) }
    }
}

private val ORDER = listOf("yes", "check", "no")

/** [judgePost] for everything the person holds. */
fun judgeFor(post: JSONObject, profiles: List<JSONObject>, today: LocalDate = LocalDate.now()): JSONObject {
    val results = profiles.map { judgePost(post, it, today) }
    val first = results.first()
    if (results.size == 1) return first
    fun rank(v: JSONObject) = ORDER.indexOf(v.getString("status")) * 2 + if (v.getString("kind") == "it") 0 else 1
    val verdicts = results.flatMap { r -> r.getJSONArray("verdicts").let { a -> List(a.length()) { a.getJSONObject(it) } } }
        .groupBy { it.getInt("n") } // the same role, seen by each qualification
        .values.map { same -> same.minBy(::rank) }
        .sortedWith(compareBy({ rank(it) }, { it.getInt("n") }))
    val status = verdicts.first().getString("status")
    val fits = verdicts.filter { it.getString("status") == status }
    return first.put("verdicts", JSONArray(verdicts))
        .put("status", status)
        .put("contract", fits.all { it.getBoolean("contract") })
        .put("it", results.any { it.getString("status") == status && it.getBoolean("it") })
}
