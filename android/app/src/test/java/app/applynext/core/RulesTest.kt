package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

private val PROFILE = JSONObject(
    """{"dob":"2003-01-15","category":"OBC-NCL","gender":null,"gate_qualified":null,"degree_completed":"2026-05-31","height_cm":170,
    "level":"Graduate","course":"B.E./B.Tech","branch":"Computer Science / IT","state":"Andhra Pradesh"}"""
)
private val TODAY = LocalDate.of(2026, 12, 22)

private fun person(level: String, course: String = "", branch: String = "", state: String = "") =
    Person(JSONObject().put("level", level).put("course", course).put("branch", branch).put("state", state))

private fun status(text: String, me: Person = Person(PROFILE)) = checkDegree(text, "", me).status

private fun entry(title: String, qualification: String, extra: String = ""): JSONObject {
    val rows = listOf("Post Name" to "Officer", "Educational Qualification" to qualification, "Age Limit" to "21 to 30 Years", "Pay Scale" to "Level 7")
        .joinToString("") { (k, v) -> "<tr><td>$k</td><td>$v</td></tr>" }
    fun t(s: String) = JSONObject().put("\$t", s)
    return JSONObject().put("id", t("post-1")).put("title", t(title)).put("published", t("2026-12-20"))
        .put("updated", t("2026-12-20")).put("content", t("<table>$rows</table>$extra"))
}

private const val ANY = "Degree in any discipline"

class RulesTest {
    @Test fun degrees() {
        assertEquals("yes", status("Bachelor's Degree in any discipline from a recognised University"))
        assertEquals("yes", status("B.E./B.Tech in Computer Science or Information Technology"))
        for (text in listOf(
            "B.E./B.Tech in Civil Engineering", "Matriculation or equivalent pass.", "MBBS degree from a recognised University",
            "Master's Degree in Economics", "B.Com Degree from a recognised University", "Bachelor's Degree in Agriculture",
            "B.E./B.Tech + M.Tech (First Class) in relevant discipline", "B.Sc. in Yoga or Yoga Therapy",
            "Essential Qualification: B.Sc. Agriculture", "Essential Qualification: Master's degree in Data Science or Statistics",
        )) assertEquals(text, "no", status(text))
        assertEquals("check", status("4 years Bachelor's Degree in listed streams"))
        assertEquals("yes", status("Bachelor's Degree from a recognised university. B.Ed. is not required."))
        assertNotEquals("yes", status("The candidate must be 12th pass."))
    }

    @Test fun mentionedSubjectDoesNotReject() {
        for (text in listOf(
            "Graduate from a recognised University + Typing speed (English 30 wpm, Hindi 25 wpm)",
            "Bachelor's Degree from a recognised university. No specific stream is prescribed. BA, B.Sc., B.Com and other Bachelor's Degree holders can apply.",
            "Bachelor's Degree in any subject with 50% marks.\nMaster's Degree.\nLaw Degree from a University in Kerala.",
        )) assertNotEquals(text, "no", status(text))
    }

    @Test fun otherDegrees() {
        val civil = person("Graduate", "B.E./B.Tech", "Civil")
        assertEquals("yes", status("B.E./B.Tech in Civil Engineering", civil))
        assertEquals("yes", status("Bachelor's Degree in any discipline", civil))
        assertEquals("no", status("B.E./B.Tech in Computer Science or Information Technology", civil))
        assertEquals("no", status("B.E./B.Tech in Mechanical Engineering", civil))
        val commerce = person("Graduate", "B.Com")
        assertEquals("yes", status("B.Com Degree from a recognised University", commerce))
        assertEquals("yes", status("Bachelor's Degree from a recognised university", commerce))
        assertEquals("no", status("B.E./B.Tech in Civil Engineering", commerce))
        assertEquals("no", status("MBBS degree from a recognised University", commerce))
        assertEquals("yes", status("LLB degree from a recognised University", person("Graduate", "LLB")))
        val science = person("Graduate", "B.Sc", "Physics / Chemistry / Maths")
        assertEquals("yes", status("B.Sc. in Physics", science))
        assertEquals("no", status("B.Sc. Agriculture", science))
        assertEquals("yes", status("Master's Degree in any discipline", person("Postgraduate", "B.E./B.Tech", "Computer Science / IT")))
    }

    @Test fun schoolLevels() {
        val tenth = person("10th")
        assertEquals("yes", status("Matriculation / 10th class pass from a recognised board", tenth))
        assertEquals("no", status("12th pass from a recognised board", tenth))
        assertEquals("no", status("Bachelor's Degree in any discipline", tenth))
        assertEquals("no", status("10th pass with ITI in Electrician trade", tenth))
        assertEquals("no", status("10th Standard / SSC or equivalent with 55% marks, along with ITI Certificate or National Trade Certificate", tenth))
        val twelfth = person("12th")
        assertEquals("no", status("CA (Final) from ICAI + Graduation.\nMust have passed 10+2.", twelfth))
        assertEquals("yes", status("10+2 or Intermediate from a recognised board", twelfth))
        assertEquals("yes", status("Matriculation pass", twelfth))
        assertEquals("check", status("12th pass with Physics and Mathematics", twelfth))
        assertEquals("yes", status("10th pass with ITI in Electrician trade", person("ITI", branch = "Electrical")))
        val diploma = person("Diploma", branch = "Civil")
        assertEquals("yes", status("Diploma in Civil Engineering", diploma))
        assertEquals("no", status("Diploma in Mechanical Engineering", diploma))
        assertEquals("no", status("B.E./B.Tech in Civil Engineering", diploma))
    }

    @Test fun categoryAndState() {
        val sc = JSONObject(PROFILE.toString()).put("category", "SC").put("dob", "1993-01-15")
        assertEquals("check", checkAge("Age Limit: 18 to 30 years", sc, TODAY, true).first)
        val general = JSONObject(PROFILE.toString()).put("category", "General").put("dob", "1993-01-15")
        assertEquals("no", checkAge("Age Limit: 18 to 30 years", general, TODAY, true).first)
        val row = JSONObject().put("qualification", "Any Graduate").put("post", "Clerk").put("board", "Kerala Water Authority").put("last_date", "2027-01-01")
        assertEquals(false, SecondSource.wanted(row, TODAY, Person(PROFILE)))
        assertTrue(SecondSource.wanted(row, TODAY, person("Graduate", state = "Kerala")))
        for (board in listOf("IIT Delhi", "UPSC", "NIT Goa", "ESIC Telangana"))
            assertTrue(board, SecondSource.wanted(row.put("board", board), TODAY, Person(PROFILE)))
        for (board in listOf("UPPSC", "MPPSC", "Goa PSC"))
            assertEquals(board, false, SecondSource.wanted(row.put("board", board), TODAY, Person(PROFILE)))
    }

    @Test fun ageAndExperience() {
        fun age(text: String) = checkAge(text, PROFILE, TODAY, true).first
        assertEquals("yes", age("Age Limit: 21 to 30 years"))
        assertEquals("no", age("Minimum 25 years and Maximum 45 years"))
        assertEquals("no", age("Born between 01.07.2008 and 01.07.2011"))
        assertEquals(6.0, yearsNeeded("Minimum 6 years of experience in Cyber Security"), 0.0)
        assertEquals(0.0, yearsNeeded("Bachelor's degree of 4 years duration"), 0.0)
    }

    private fun judge(title: String, qualification: String = ANY, extra: String = "") =
        judgePost(parsePost(entry(title, qualification, extra))!!, PROFILE, TODAY)

    @Test fun wholePosts() {
        val job = judge("ABC Officer | Last Date 10-01-2027")
        assertEquals("yes", job.getString("status"))
        assertEquals("2027-01-10", job.getString("last_date"))
        val contract = judge("ABC Officer | Last Date 10-01-2027", extra = "<p>Engagement is on contract basis.</p>")
        assertEquals("yes", contract.getString("status"))
        assertTrue(contract.getBoolean("contract"))
        assertEquals("no", judge("ABC Apprentice | Last Date 10-01-2027").getString("status"))
        assertEquals("no", judge("ABC General Manager | Last Date 10-01-2027").getString("status"))
        assertEquals("yes", judge("ABC Officer | Last Date 10-01-2027", extra = "<h3>Eligibility</h3><p>Retired government employees may also apply.</p>").getString("status"))
        assertNull(parsePost(entry("Latest Bank Jobs 2026 (12442 Vacancies Open Now)", "x")))
    }

    @Test fun secondSource() {
        val list = """<table><tr><th>Post Date</th><th>Recruitment Board</th><th>Exam / Post Name</th><th>Qualification</th>
<th>Last Date</th></tr><tr><td>01/12/2026</td><td>ABC Bank</td><td>Officer - 5 Posts</td><td>Any Graduate</td>
<td>10-01-2099</td><td><a href="https://www.freejobalert.com/articles/abc-bank-officer-123">Get Details</a></td></tr></table>"""
        val page = """<h1>ABC Bank Officer Recruitment 2099</h1><div class="entry-content"><h2>Overview</h2><table>
<tr><td>Post Name</td><td>Officer</td></tr></table><h2>Important Links</h2><table><tr><td>Official Notification</td>
<td><a href="https://abc.example/n.pdf">Click Here</a></td></tr></table></div></article>"""
        val row = SecondSource.rows(list).first()
        assertTrue(SecondSource.wanted(row, TODAY, Person(PROFILE)))
        val post = SecondSource.read(row, page)!!
        assertEquals("fja-123", post.getString("id"))
        assertEquals("2099-01-10", post.getString("last_date"))
        assertEquals("https://abc.example/n.pdf", post.getString("notification"))

        fun job(title: String, posts: String) = JSONObject().put("title", title).put("vacancies", posts).put("last_date", "2027-01-01")
        val main = listOf(job("NABARD Assistant Manager Recruitment 2027", "158"), job("UPSC CDS 1 Notification", "451"))
        val extra = listOf(job("NABARD Grade A Recruitment 2026", "158"), job("UPSC NDA NA Recruitment", "394"))
        assertEquals(listOf("UPSC NDA NA Recruitment"), extra.filterNot(SecondSource.repeats(main)).map { it.getString("title") })
    }

    @Test fun savedPostsAreJudgedAndExpiredOnesDropped() {
        val dates = listOf(LocalDate.now().plusDays(20), LocalDate.of(2001, 1, 10))
        val posts = dates.map { parsePost(entry("ABC Bank Officer | Last Date ${"%02d-%02d-%d".format(it.dayOfMonth, it.monthValue, it.year)}", ANY))!! }
        val file = File.createTempFile("posts", ".json").apply { writeText(JSONArray(posts).toString()); deleteOnExit() }
        val out = judgeAll(file, PROFILE).objects()
        assertEquals(listOf("yes" to "bank"), out.map { it.getString("status") to it.getString("photo") })
    }

    @Test fun secondSourceJobsAreReadFromTheirOwnFile() {
        val last = LocalDate.now().plusDays(20)
        fun post(id: String, name: String) =
            parsePost(entry("$name | Last Date ${"%02d-%02d-%d".format(last.dayOfMonth, last.monthValue, last.year)}", ANY))!!.put("id", id)
        val file = File.createTempFile("posts", ".json").apply { writeText(JSONArray(listOf(post("1", "ABC Bank Officer"))).toString()); deleteOnExit() }
        // The last line was cut short while it was being written.
        extraFile(file).apply { writeText("${post("fja-2", "IIT Delhi Assistant")}\n\n{\"id\":\"fja-3\",\"ti"); deleteOnExit() }
        val first = judgeAll(file, PROFILE)
        assertEquals(listOf("1", "fja-2"), first.objects().map { it.getString("id") })
        first.objects().forEach { it.put("mark", "kept") }
        assertEquals(2, judgeAll(file, PROFILE, first).objects().count { it.has("mark") }) // nothing changed: same answers
        assertEquals(0, judgeAll(file, PROFILE, first, "newer app").objects().count { it.has("mark") })
    }

    @Test fun noticeTopicsPointToTheRightPages() {
        val found = topicPages(listOf("Intro", "Scheme of\nExamination", "Syllabus and exam centres")).getJSONArray("topics").objects()
        assertEquals(listOf("Syllabus [3]", "Exam pattern [2]", "Exam centres [3]"), found.map { "${it.getString("topic")} ${it.getJSONArray("pages")}" })
    }
}
