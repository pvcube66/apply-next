package app.applynext.core

import app.applynext.Job
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val ME = JSONObject(
    """{"dob":"2003-01-15","category":"General","degree_completed":"2026-05-31",
    "level":"Graduate","course":"B.E./B.Tech","branch":"Computer Science / IT","state":"Kerala"}"""
)

private const val RULE = "Candidates should apply online before the last date.\n" +
    "B.E./B.Tech in Civil Engineering from a recognised University.\n" +
    "Minimum 3 years experience in site work.\n" +
    "Age: 18 to 20 years.\n" +
    "Should have a typing speed of 30 wpm."

class ExplainTest {
    private fun line(reason: String, rule: String = RULE) = sourceLine(reason, "Officer", rule, "", null, ME)

    @Test fun eachReasonPointsAtItsOwnLine() {
        val degree = checkDegree("B.E./B.Tech in Civil Engineering from a recognised University.", "Officer", Person(ME)).reason
        assertEquals("B.E./B.Tech in Civil Engineering from a recognised University.", line(degree))
        assertEquals("Minimum 3 years experience in site work.", line("Needs 3+ years of experience after degree"))
        assertEquals("Should have a typing speed of 30 wpm.", line("Has a typing speed test"))
        val age = checkAge("Age: 18 to 20 years.", ME, null, true).second
        assertEquals("Age: 18 to 20 years.", line(age))
    }

    @Test fun noLineIsGuessed() {
        assertNull(line("Qualification not stated clearly"))
        assertNull(line("Age limit not stated clearly"))
        assertNull(line("Private bank, not a govt job"))
        assertNull(line("Only for women"))
        assertNull(line("Has a typing speed test", "Degree in any discipline."))
    }

    @Test fun theUsersAnswerWinsAndCanBeUndone() {
        val verdict = JSONObject().put("role", "Officer").put("status", "no")
        val job = Job.from(JSONObject().put("id", "1").put("title", "A Recruitment 2026").put("status", "no")
            .put("verdicts", JSONArray().put(verdict)))
        val moved = job.moved("yes")
        assertEquals("yes", moved.status)
        assertEquals("no", moved.appStatus)
        assertEquals("the roles shown stay the ones the app judged", 1, moved.myRoles.size)
        assertEquals("no", moved.moved(null).status)
    }
}
