package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private val TODAY = LocalDate.of(2026, 12, 22)
private val BASE = """{"dob":"2003-01-15","category":"General","degree_completed":"2026-05-31","level":"Graduate",
    "course":"B.E./B.Tech","branch":"Civil","state":"Kerala"}"""

private fun me(change: (JSONObject) -> Unit = {}) = JSONObject(BASE).also(change)

private fun post(vararg roles: Pair<String, String>) = JSONObject()
    .put("id", "1").put("title", "Board Recruitment 2026").put("posts", "Engineer").put("body", "Regular basis. Pay Level 7.")
    .put("labels", JSONArray()).put("age", "18 to 30 Years").put("salary", "Level 7")
    .put("roles", JSONArray(roles.map { JSONArray().put(it.first).put(it.second) }))

private fun status(job: JSONObject, profile: JSONObject) = judgeFor(job, variants(profile), TODAY).getString("status")

class MultiTest {
    private val both = me { it.put("branches", JSONObject().put("B.E./B.Tech", JSONArray().put("Civil").put("Mechanical"))) }

    @Test fun eachBranchCounts() {
        val job = post("Engineer" to "B.E./B.Tech in Mechanical Engineering")
        assertEquals("no", status(job, me()))
        assertEquals("yes", status(job, both))
    }

    @Test fun eachRoleKeepsItsBestAnswer() {
        val job = post("Site Engineer" to "B.E./B.Tech in Civil Engineering", "Plant Engineer" to "B.E./B.Tech in Mechanical Engineering",
            "Doctor" to "MBBS degree from a recognised University")
        val verdicts = judgeFor(job, variants(both), TODAY).getJSONArray("verdicts")
        val byRole = (0 until verdicts.length()).associate { verdicts.getJSONObject(it).let { v -> v.getString("role") to v.getString("status") } }
        assertEquals(mapOf("Site Engineer" to "yes", "Plant Engineer" to "yes", "Doctor" to "no"), byRole)
    }

    @Test fun aSecondDegreeCounts() {
        val job = post("Officer" to "B.Sc in Physics from a recognised University")
        val two = me {
            it.put("courses", JSONArray().put("B.E./B.Tech").put("B.Sc"))
                .put("branches", JSONObject().put("B.Sc", JSONArray().put("Physics / Chemistry / Maths")))
        }
        assertEquals("no", status(job, me()))
        assertTrue(status(job, two) != "no")
        // A branch stays with its own degree: no "B.Tech in Physics" is made up.
        assertEquals(listOf("B.E./B.Tech" to "Civil", "B.Sc" to "Physics / Chemistry / Maths"),
            variants(two).map { it.getString("course") to it.getString("branch") })
    }

    @Test fun oneQualificationIsUnchanged() {
        val job = post("Engineer" to "B.E./B.Tech in Civil Engineering")
        assertEquals(judgePost(job, me(), TODAY).toString(), judgeFor(job, variants(me()), TODAY).toString())
    }
}
