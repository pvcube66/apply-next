/** Who the jobs are matched to: any qualification from 10th upwards, any home state. */
package app.applynext.core

import org.json.JSONObject

val LEVELS = listOf("10th", "12th", "ITI", "Diploma", "Graduate", "Postgraduate")
val COURSES = listOf("B.E./B.Tech", "B.Sc", "B.Com", "B.A", "BCA", "BBA", "LLB", "MBBS", "B.Pharm", "B.Sc Nursing", "B.Ed", "Other")
const val CSIT = "Computer Science / IT"

private class Branch(val rule: String, val drop: List<String> = emptyList())

private val BRANCH = linkedMapOf(
    CSIT to Branch(IT_BRANCH),
    "Electronics" to Branch("electronics|\\bece\\b", listOf("electronics")),
    "Electrical" to Branch("electrical|\\beee\\b", listOf("electrical")),
    "Mechanical" to Branch("mechanical", listOf("mechanical")),
    "Civil" to Branch("\\bcivil\\b", listOf("\\bcivil\\b")),
    "Chemical" to Branch("chemical", listOf("chemical")),
    "Agriculture" to Branch("agricultur|horticultur", listOf("agricultur", "horticultur")),
    "Biotechnology" to Branch("biotech", listOf("biotech")),
    "Commerce" to Branch("commerce|b\\.? ?com\\b|accounting", listOf("commerce", "b\\.? ?com\\b")),
    "Physics / Chemistry / Maths" to Branch("physics|chemistry|mathemat", listOf("physics", "chemistry", "statistic")),
    "Life sciences" to Branch("life science|botany|zoology|microbio", listOf("life science", "botany", "zoology")),
    "Arts / Humanities" to Branch("history|economics|english|political science|sociology|hindi", listOf("hindi", "economics", "psycholog", "geograph")),
    "Law" to Branch("\\blaw\\b|llb", listOf("law\\b", "llb")),
    "Medicine" to Branch("medical|mbbs", listOf("medical")),
    "Nursing" to Branch("nursing", listOf("nursing")),
    "Pharmacy" to Branch("pharma", listOf("pharma")),
    "Education" to Branch("education", listOf("(?-i:\\bB\\. ?E[dD]\\b|\\bB ?E[dD]\\b)")),
    "Other" to Branch("(?!)"),
)
val BRANCHES = BRANCH.keys.toList()

private val COURSE_RULE = mapOf(
    "B.E./B.Tech" to TECH,
    "B.Sc" to "\\bb\\.? ?sc\\b|bachelor of science",
    "B.Com" to "\\bb\\.? ?com\\b|bachelor of commerce|commerce graduate",
    "B.A" to "\\bb\\.a\\b|(?-i:\\bBA\\b)|bachelor of arts|arts graduate",
    "BCA" to "\\bbca\\b|bachelor of computer applications?",
    "BBA" to "\\bbba\\b|bachelor of business",
    "LLB" to "\\bllb\\b|\\bll\\.b|law degree|degree in law",
    "MBBS" to "mbbs",
    "B.Pharm" to "b\\.? ?pharm|degree in pharmacy",
    "B.Sc Nursing" to "nursing",
    "B.Ed" to "(?-i:\\bB\\. ?E[dD]\\b|\\bB ?E[dD]\\b)|bachelor of education",
)

/** Courses where the subject is already decided by the course itself. */
private val FIXED_BRANCH = mapOf(
    "B.Com" to "Commerce", "BCA" to CSIT, "BBA" to "Other", "LLB" to "Law", "MBBS" to "Medicine",
    "B.Pharm" to "Pharmacy", "B.Sc Nursing" to "Nursing", "B.Ed" to "Education",
)

fun needsBranch(level: String, course: String) = when (level) {
    "10th", "12th" -> false
    "ITI", "Diploma", "Postgraduate" -> true
    else -> course !in FIXED_BRANCH
}

class State(val own: String, val short: String, val page: String? = null)

val STATE_INFO = linkedMapOf(
    "Andhra Pradesh" to State("andhra|\\bappsc\\b(?!.*arunachal)|aphc", "AP", "ap"),
    "Arunachal Pradesh" to State("arunachal", "Arunachal"),
    "Assam" to State("assam|\\bapsc\\b", "Assam", "assam"),
    "Bihar" to State("bihar|\\bbpsc\\b|\\bbssc\\b|biada", "Bihar", "bihar"),
    "Chhattisgarh" to State("chhattisgarh|\\bcgpsc\\b|cgssb", "Chhattisgarh", "chhattisgarh"),
    "Delhi" to State("delhi|\\bdsssb\\b", "Delhi", "delhi"),
    "Goa" to State("\\bgoa\\b", "Goa"),
    "Gujarat" to State("gujarat|\\bgpsc\\b|gprb", "Gujarat", "gujarat"),
    "Haryana" to State("haryana|\\bhpsc\\b|hssc", "Haryana", "haryana"),
    "Himachal Pradesh" to State("himachal|\\bhppsc\\b", "Himachal", "hp"),
    "Jammu and Kashmir" to State("jammu|kashmir|\\bjkpsc\\b|jkssb", "J&K", "jk"),
    "Jharkhand" to State("jharkhand|\\bjpsc\\b|\\bjssc\\b", "Jharkhand", "jharkhand"),
    "Karnataka" to State("karnataka|\\bkpsc\\b|\\bkea\\b", "Karnataka", "karnataka"),
    "Kerala" to State("kerala", "Kerala", "kerala"),
    "Madhya Pradesh" to State("madhya pradesh|\\bmppsc\\b|mppeb|vyapam|mprdc", "MP", "mp"),
    "Maharashtra" to State("maharashtra|\\bmpsc\\b|mahatransco", "Maharashtra", "maharashtra"),
    "Manipur" to State("manipur", "Manipur"),
    "Meghalaya" to State("meghalaya", "Meghalaya"),
    "Mizoram" to State("mizoram", "Mizoram"),
    "Nagaland" to State("nagaland", "Nagaland"),
    "Odisha" to State("odisha|\\bopsc\\b|\\bossc\\b|\\bosssc\\b", "Odisha", "odisha"),
    "Punjab" to State("punjab(?! (national|and sind))|\\bppsc\\b|psssb", "Punjab", "punjab"),
    "Rajasthan" to State("rajasthan|\\brpsc\\b|\\brsmssb\\b", "Rajasthan", "rajasthan"),
    "Sikkim" to State("sikkim", "Sikkim"),
    "Tamil Nadu" to State("tamil ?nadu|\\btnpsc\\b|tangedco|\\btnusrb\\b", "Tamil Nadu", "tn"),
    "Telangana" to State("telangana|\\btspsc\\b|\\btgpsc\\b|\\btslprb", "Telangana", "telangana"),
    "Tripura" to State("tripura", "Tripura"),
    "Uttar Pradesh" to State("uttar pradesh|\\buppsc\\b|\\bupsssc\\b", "UP", "up"),
    "Uttarakhand" to State("uttarakhand|\\bukpsc\\b|\\buksssc\\b", "Uttarakhand", "uttarakhand"),
    "West Bengal" to State("west bengal|\\bwbpsc\\b", "West Bengal", "wb"),
)

class Person(val profile: JSONObject) {
    val level = profile.text("level").ifEmpty { "Graduate" }
    val below = level in listOf("10th", "12th", "ITI", "Diploma")
    val postgraduate = level == "Postgraduate"
    val course = if (below) level else profile.text("course").ifEmpty { "B.E./B.Tech" }
    val tech = !below && course == "B.E./B.Tech"
    private val branchName = FIXED_BRANCH[course] ?: profile.text("branch").ifEmpty { if (tech) CSIT else "Other" }
    val csit = branchName == CSIT && level != "10th" && level != "12th"
    private val branch = if (level == "10th" || level == "12th") BRANCH.getValue("Other") else BRANCH[branchName] ?: BRANCH.getValue("Other")

    /** Wording that names my subject. */
    val branchRule = branch.rule

    /** Words that say a post or a role is in my field. */
    val field = if (csit) IT_WORD else branch.rule
    val fieldName = if (csit) "IT" else branchName
    val branchLabel = if (csit) "Computer Science / IT" else branchName

    /** Other people's subjects. */
    val otherSubjects = (OTHER_BRANCH_WORDS - branch.drop.toSet() + if (csit) emptyList() else listOf("computer|information tech"))
        .joinToString("|")

    /** Professional qualifications I do not hold. */
    val professional = (PROFESSIONAL_WORDS - when (course) {
        "LLB" -> listOf("\\bllb\\b", "\\bll\\.b", "degree in law", "law degree")
        "MBBS" -> listOf("mbbs")
        "B.Pharm" -> listOf("b\\.? ?pharm")
        "B.Sc Nursing" -> listOf("nursing")
        "B.Ed" -> listOf("(?-i:\\bB\\. ?E[dD]\\b|\\bB ?E[dD]\\b)")
        else -> emptyList()
    }.toSet()).joinToString("|")

    val courseRule = COURSE_RULE[course]
    val otherCourses = COURSE_RULE.filterKeys { it != course && it != "B.Sc Nursing" }
    val degreeName = if (tech) "B.Tech" else course

    /** Also show jobs that ask for less than I have. */
    val showLower = if (profile.isNull("show_lower")) below else profile.getBoolean("show_lower")

    val state = profile.text("state")
    val home = STATE_INFO[state]

    val category = profile.text("category")
    val relaxYears = when {
        category.startsWith("OBC") -> 3
        category == "SC" || category == "ST" -> 5
        else -> 0
    }
    val relaxName = if (category.startsWith("OBC")) "OBC" else category

    /** When this changes, the second source has to be read again. */
    val searchKey = "$level|$state|$showLower"
}
