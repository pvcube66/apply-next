/**
 * Decides, role by role, whether the profile fits a job. Every role ends as one of:
 * yes   - the post states rules and the profile meets them
 * check - the post is unclear, or needs something the profile does not say
 * no    - a stated rule is not met, or it is outside what the user wants
 */
package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ---------- what counts as a job: permanent first, training posts left out ----------

// Training posts are never offered. The rest are jobs too, only shown as contract.
private val NOT_PERMANENT = listOf(
    "apprentice" to "Apprenticeship, not a permanent job",
    "\\bintern(ship)?s?\\b" to "Internship, not a permanent job",
    "\\bjrf\\b|\\bsrf\\b|research (fellow|associate)|project (associate|assistant|scientist|staff|engineer|fellow)|" +
        "young professional|\\byp\\b|resource person|field investigator" to "Temporary research/project job",
    "guest (faculty|teacher|lecturer)|visiting (faculty|consultant)|part[- ]time" to "Temporary teaching/part-time job",
    "senior resident|junior resident" to "Fixed-term medical job",
    "\\bconsultants?\\b|\\badvis[oe]rs?\\b" to "Consultant job, not permanent",
)
private const val CONTRACT =
    "contract(ual)? (basis|period|engagement|appointment|post|position|duration|job|recruitment)|on contract\\b|" +
    "contractual(?! (employee|staff|service|experience|worker|labour))|fixed[- ]term|purely temporary|" +
    "temporary basis|short[- ]term|tenure basis|period of engagement|engagement period|initial(ly)? (engagement|contract)|" +
    "walk[- ]in"
private const val REGULAR =
    "regular basis|permanent|regular (post|vacanc|recruit|employ)|pay (level|matrix|scale)|\\blevel[- ]?\\d|" +
    "\\b7th cpc|\\bcpc\\b|\\bibps\\b|probation|\\b(jmgs?|mmgs?|smgs?)\\b|scale[- ]i|\\be-?[0-3]\\b|" +
    "ida (pay|pattern)|\\bt-[1-6]\\b|group[- ]['‘]?[abc]\\b|₹? ?[\\d,]{5,} ?[-–] ?₹? ?[\\d,]{5,}|trainee|\\brbi\\b|\\bupsc\\b|\\bssc\\b|\\brrb\\b|railway recruitment"
private const val PRIVATE = "south indian bank|tamilnad mercantile|federal bank|karur vysya|city union bank|" +
    "hdfc|icici|axis bank|kotak|karnataka bank|dhanlaxmi|csb bank"
private val SPECIAL = listOf(
    "\\bdeputation\\b(?! allowance)" to "Deputation: only for people already in govt service",
    "ex-?servicem[ae]n (vacancy|recruitment|only)|recruitment of ex-?servicem" to "Only for ex-servicemen",
    "sports quota" to "Sports quota only",
    "cultural quota|scouts (&|and) guides" to "Cultural/Scouts quota only",
    "pratibha setu|non-recommended candidates" to "Only for UPSC 'Pratibha Setu' list candidates",
    "\\bretired\\b.{0,40}(officer|official|employee|personnel|rank)(?![^.\\n]{0,40}(may|can) also)" to "For retired officers",
    "land[- ]?losers?\\b" to "Only for families whose land was acquired",
)

internal const val IT_WORD =
    "computer|software|(?-i:\\bIT\\b)|\\bi\\.t\\.|information (tech|system|security)|programm(er|ing)|developer|" +
    "cyber|data (scien|engineer|analy|cent|base)|databases?\\b|network(ing)? (engineer|admin|manag)|\\bai\\b|machine learning|" +
    "artificial intell|cloud|devops|\\bcse?\\b|system(s)? (admin|analyst|engineer|officer)|informatics|full stack|digital"
internal const val IT_BRANCH =
    "computer (science|engg|engineering|application|tech)|information (tech|science|security)|\\bcse?\\b ?(/|&|and|,|\\)|engineering|related)|" +
    "\\bcse\\b|(?-i:\\bIT\\b ?(/|&|,|\\)|discipline|engineering|Engineering)|[/,&(] ?(CS|IT)\\b)|software eng|data science|artificial intell"

// ---------- qualification wording ----------

internal const val TECH =
    "(b\\.? ?tech|(?-i:\\bB\\. ?E\\b|\\bBE\\b)|engineering (degree|graduate)|(degree|graduat\\w*|bachelor\\S* degree)[^.;\\n]{0,45}(engineering|technology))"
private const val OPEN_STREAM =
    "any (degree|graduat|discipline|subject|stream|branch|field)|(degree|graduat\\w*) (in|of) any\\b|(any|every) graduate|any bachelor|" +
    "no specific (stream|discipline|subject|branch)"
private const val ANY_DEGREE =
    "no specific (stream|discipline|subject|branch)|any bachelor|any (degree|graduat|discipline|subject|stream|branch|field)|(degree|graduat\\w*) (in|of) any\\b|any recogni[sz]ed degree|" +
    "(bachelor\\S*( degree)?|graduat\\w+|\\bdegree)( \\([^)]*\\))?( or (its )?equivalent)?( degree)? (from|of) (a |an |any )?" +
    "(statutory |govt\\.? |government )?(recogni[sz]ed|university|statutory)|(any|every) graduate"
internal val OTHER_BRANCH_WORDS = listOf(
    "\\byoga\\b", "ayurveda", "naturopathy", "\\bayush\\b", "\\bcivil\\b", "mechanical", "electrical", "electronics", "metallurg", "mining", "chemical", "automobile", "instrumentation", "aeronaut", "textile", "agricultur", "horticultur", "veterinary", "fisher", "biotech", "pharma", "nursing", "medical", "architect", "geolog", "physics", "chemistry", "\\bfire\\b", "marine", "naval arch", "petroleum", "environmental", "food (sc|tech)", "forestry", "commerce", "b\\.? ?com\\b", "law\\b", "llb", "social work", "library", "journalism", "mass comm", "hindi", "statistic", "economics", "home science", "life science", "botany", "zoology", "(?-i:\\bB\\. ?E[dD]\\b|\\bB ?E[dD]\\b)", "yoga", "ayurved", "hotel", "physical education", "psycholog", "geograph", "surveying", "geomatic", "fine art", "\\bbba\\b", "business admin",
)
private val OTHER_BRANCH = OTHER_BRANCH_WORDS.joinToString("|")
private const val HIGHER =
    "master|\\bm\\.? ?(tech|sc|com|phil|a)\\b|\\bm\\.? ?e\\.|post[- ]?graduat|\\bpg\\b|\\bmba\\b|pgdm|ph\\.? ?d|doctorate|\\bmca\\b"
internal val PROFESSIONAL_WORDS = listOf(
    "mbbs", "\\bmd\\b", "\\bdnb\\b", "\\bb\\.?d\\.?s\\b", "nursing", "\\bgnm\\b", "\\banm\\b", "b\\.? ?pharm", "chartered account", "\\bca\\b(?! intermediate)", "\\bcma\\b", "icwa", "\\bllb\\b", "\\bll\\.b", "degree in law", "law degree", "(?-i:\\bB\\. ?E[dD]\\b|\\bB ?E[dD]\\b)", "b\\.?v\\.?sc", "\\bicsi\\b", "company secretary", "physiotherap", "paramedical", "commercial pilot", "hom(o?e)opath", "unani", "siddha", "foreign[- ]going", "master mariner",
)
private val PROFESSIONAL = PROFESSIONAL_WORDS.joinToString("|")
private const val LOWER = "10th|12th|matric|sslc|\\biti\\b|intermediate|10\\+2|8th|diploma|high school|higher secondary"
private const val BACHELOR =
    "bachelor|graduat(e|ion|ed)\\b|b\\.? ?tech|(?-i:\\bB\\. ?E\\b|\\bBE\\b)|\\bdegree\\b|b\\.? ?sc|b\\.? ?com|\\bbca\\b|\\bbba\\b"
private const val OPTIONAL = "desirable|preferr?(ed|ence|ably|ential)|added advantage|will be an advantage|weightage"

internal val SKILL_NEEDS = listOf(
    Triple("shorthand|stenograph", "no", "Needs shorthand skill"),
    Triple("\\bgate\\b(?!way)", "gate", ""),
    Triple("\\bnet\\b(?!work)[^.]{0,20}(qualif|score|exam)|ugc[- ]net|csir[- ]net", "check", "Needs NET qualification"),
    Triple("typing|\\bwpm\\b|words per minute", "check", "Has a typing speed test"),
    Triple("'?o'? ?\\W?level|ccc certificate", "check", "Asks for NIELIT 'O' Level or similar certificate"),
    Triple("driving licen[cs]e", "check", "Needs a driving licence"),
    Triple("cisa|cissp|cism|oscp|ceh\\b", "check", "Asks for a security certificate"),
)

private val STATES = ("Telangana|Tamil Nadu|Karnataka|Kerala|Maharashtra|Gujarat|Rajasthan|Uttar Pradesh|Madhya Pradesh|Bihar|Jharkhand|" +
    "Odisha|West Bengal|Assam|Punjab|Haryana|Himachal Pradesh|Uttarakhand|Chhattisgarh|Goa|Tripura|Manipur|Meghalaya|" +
    "Mizoram|Nagaland|Sikkim|Arunachal Pradesh|Jammu").split("|")
private const val STATE_BODY =
    "\\b(?!UPSC)(tn|ts|tg|k|ker|m|mah|g|r|up|mp|b|j|jk|o|wb|a|h|hp|uk|cg|t|n|s)psc\\b|\\w*sssc\\b|\\bdsssb\\b|jkssb|\\bossc\\b|cgssb|psssb|hssc|" +
    "\\bjssc\\b|\\bbssc\\b|mppeb|vyapam|\\bkea\\b|state (govt|government|police|co-?op)|high court|district court|" +
    "(up|bihar|gujarat|haryana|punjab|rajasthan|assam|kerala|odisha|mp|west bengal|maharashtra|karnataka|tamil nadu|" +
    "telangana|jharkhand|chhattisgarh|himachal|uttarakhand|goa|uttar pradesh) (police|psc|govt|state|prison|forest)|" +
    "mprdc|biada|gprb|mahatransco|tangedco|\\bbmc\\b|municipal"

private val NUM = "zero one two three four five six seven eight nine ten eleven twelve".split(" ")
private const val NOT_NEEDED = "\\b(is|are) not (required|mandatory|needed|necessary)\\b"

/** Removes "desirable / preferred / not required" sentences so they never cause a rejection. */
internal fun dropOptional(text: String) = text.splitBy("(?<=[.;])\\s+(?=[A-Z])|\\n")
    .filter { !it.has(OPTIONAL) && !it.has(NOT_NEEDED) }.joinToString("\n")

/** Smallest number of years of experience asked for, or 0. */
internal fun yearsNeeded(text: String): Double {
    val t = rx("\\b(" + NUM.joinToString("|") + ")\\b", "i").replace(text) { NUM.indexOf(it.groupValues[1].lowercase()).toString() }
        .sub("\\(0?\\d+\\)", "")
    if (t.has("no (prior |previous )?experience|experience (is )?not (required|necessary)|freshers? (can|are|may)")) return 0.0
    val found = mutableListOf<Double>()
    for (m in rx("(\\d{1,2})\\s*\\+?\\s*(?:(?:-|–|to|or)\\s*\\d{1,2}\\s*\\+?\\s*)?(years?|months?)\\b", "i").findAll(t)) {
        val before = t.substring(maxOf(0, m.range.first - 70), m.range.first)
        val after = t.substring(m.range.last + 1, minOf(t.length, m.range.last + 91))
        val near = after.splitBy("[.;\\n]").first()
        val lead = before.splitBy("[.;\\n]").last()
        if (near.has("^\\W*(full[- ]time |regular |duration )*(degree|diploma|course|integrated|mba|b\\.|pg|master|post grad)")) continue
        if (lead.has("\\bage\\b|\\baged\\b|relax|gap") || near.has("^\\W*(of age|relax|for (sc|obc|st)|as on)")) continue
        if (near.has("experience|^\\W*(of )?(regular |continuous |active )*(service|practice)") || lead.has("experience[^.]{0,50}$"))
            found += m.groupValues[1].toInt() / (if (m.groupValues[2].lowercase().startsWith("month")) 12.0 else 1.0)
    }
    return found.minOrNull() ?: 0.0
}

private fun ageOn(dob: LocalDate, day: LocalDate) = ChronoUnit.YEARS.between(dob, day).toInt()

private val DAY = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)

/** (status, reason). status: yes / no / check / unknown */
internal fun checkAge(text: String, profile: JSONObject, lastDate: LocalDate?, mayRelax: Boolean): Pair<String, String> {
    val dob = LocalDate.parse(profile.getString("dob"))
    val me = Person(profile)
    val obc = me.category.startsWith("OBC")
    val relax = if (mayRelax) me.relaxYears else 0
    text.find("born (?:between|from)(.{0,70})")?.let { m ->
        val ds = findDates(m.groupValues[1])
        if (ds.size >= 2) {
            val lo = minOf(ds[0], ds[1])
            val hi = maxOf(ds[0], ds[1])
            if (dob in lo..hi) return "yes" to "Birth date is inside the allowed range"
            if (relax > 0 && dob > LocalDate.of(lo.year - relax, lo.month, minOf(lo.dayOfMonth, 28)) && dob < lo)
                return "check" to "Birth date fits only with ${me.relaxName} age relaxation"
            return "no" to "Birth date must be between ${DAY.format(lo)} and ${DAY.format(hi)}"
        }
    }
    val on = text.find("as on\\W*(.{0,30})")
    val ref = on?.let { findDates(it.groupValues[1]).firstOrNull() } ?: lastDate ?: LocalDate.now()
    val age = ageOn(dob, ref)

    if (obc) { // an explicit OBC limit beats the general one
        val m = text.find("(\\d\\d) ?years? ?\\(? ?(?:for )?obc|obc[^\\d\\n]{0,25}(\\d\\d) years")
        val top = m?.let { it.groupValues[1].ifEmpty { it.groupValues[2] }.toInt() } ?: 0
        if (top >= 20) // smaller numbers are relaxation years
            return if (age <= top) "yes" to "Age $age, OBC limit $top" else "no" to "Age $age is over the OBC limit $top"
    }

    val clean = text.sub("relax[^.\\n]*|[^.\\n]*relaxable[^.\\n]*", " ", "i")
    var ranges = rx("\\b(\\d\\d)\\s*(?:years?)?\\s*(?:-|–|to)\\s*(\\d\\d)\\b(?!\\.)").findAll(clean)
        .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
        .filter { (a, b) -> a >= 14 && a < b && b <= 70 }.toList()
    // "27 to 40 years (post-wise)" lists the maximum age of different posts, not a minimum of 27
    if (ranges.isNotEmpty() && clean.has("(post|category|level)[- ]?wise|varies|as per post|per post") && ranges.minOf { it.first } > 21) {
        val low = ranges.minOf { it.first }
        return if (age <= low) "yes" to "Age $age is under every post's limit ($low+)" else "check" to "Age limit differs by post"
    }
    if (ranges.isNotEmpty() && ranges.all { it.first >= 27 } && !clean.has("minimum"))
        return "check" to "Age range is unclear; check the minimum age for your post"
    fun numbers(p: String) = rx(p, "i").findAll(clean).map { it.groupValues[1].toInt() }.toList()
    val mins = numbers("(?:minimum|not less than|attained(?: the age of)?|at least)[^\\d.\\n]{0,25}(\\d\\d)\\b(?! ?%)(?= ?years)")
    var maxs = numbers("(?:max(?:imum)?|not exceed\\w*|not more than|below|up ?to|upper age|within|under)[^\\d.\\n]{0,45}(\\d\\d)\\b(?= ?years)")
    if (ranges.isEmpty()) {
        val lo = mins.firstOrNull() ?: 0
        if (maxs.isEmpty() && mins.isEmpty()) maxs = numbers("\\b([2-6]\\d) years\\b(?![^.\\n]{0,40}experience)")
        if (maxs.isEmpty() && lo == 0) return "unknown" to "Age limit not stated clearly"
        ranges = maxs.ifEmpty { listOf(99) }.map { lo to it }
    }
    ranges.firstOrNull { age in it.first..it.second }?.let { (lo, hi) ->
        if (ranges.toSet().size > 1 && !ranges.all { age in it.first..it.second }) return "check" to "Age limit differs by post"
        return "yes" to "Age $age fits " + if (hi != 99) "${if (lo == 0) 18 else lo}-$hi" else "minimum $lo"
    }
    if (ranges.any { age < it.first }) return "no" to "Age $age is below the minimum ${ranges.minOf { it.first }}"
    val top = ranges.maxOf { it.second }
    return if (age <= top + relax) "check" to "Age $age is over $top; fits only with ${me.relaxName} relaxation"
    else "no" to "Age $age is over the limit $top"
}

// Posts a new graduate is never appointed to directly.
private const val SENIOR = "general manager|\\bsr\\.? manager|senior manager|\\bchief\\b|\\bdirector\\b|\\b[ADC]GM\\b"

/**
 * True when the degree itself must be in another subject. A subject that is only
 * mentioned (a Hindi typing test, "B.Com holders may also apply") does not count.
 */
private fun subjectBound(text: String, me: Person): Boolean {
    val subject = "(?:${me.otherSubjects})"
    val degree = "(?:bachelor\\S*|degree|graduat\\w*|b\\.? ?sc\\b\\.?|b\\.? ?a\\b\\.?)"
    return text.has("$degree[^.;\\n+]{0,30}?\\b(?:in|of|with)\\b[^.;\\n+]{0,90}?$subject") ||
        text.has("$subject[^.;,\\n+/]{0,25}?(?:degree|graduat)") ||
        text.has("(?:b\\.? ?sc\\b\\.?|bachelor of)\\s*\\(?$subject")
}

internal class Degree(val status: String, val reason: String, val kind: String = "")

private const val TENTH = "10th|matric|sslc|\\bclass (x|10)\\b|tenth|high school"
private const val TWELFTH = "12th|intermediate|10\\+2|higher secondary|\\bclass (xii|12)\\b"
private const val ITI = "\\biti\\b|industrial training"

private const val DEGREE_WORD = "bachelor|graduat(e|ion)\\b|b\\.? ?tech|(?-i:\\bB\\. ?E\\b|\\bBE\\b)|\\bdegree\\b(?! of)|b\\.? ?sc|b\\.? ?com|\\bbca\\b|\\bbba\\b"

/**
 * For people who have not finished a degree. Each sentence is one condition, and "or" inside it
 * gives a choice. Anything doubtful ends as "check" rather than "yes".
 */
private fun checkSchool(req: String, me: Person): Degree {
    if (req.has(me.professional)) return Degree("no", "Needs a professional qualification")
    val text = req.sub("\\bor (its |an? )?equivalent\\b", "", "i")
    // "10th pass along with ITI" needs both.
    if (me.level != "ITI" && me.level != "Diploma" &&
        text.has("(along with|\\bwith\\b|\\bplus\\b|\\+|\\band\\b)[^.;\\n]{0,60}($ITI|trade certificate)")
    ) return Degree("no", "Also needs an ITI certificate")

    var best: Degree? = null
    var tooHigh = false
    var otherTrade = false
    for (line in text.splitBy("(?<=[.;])\\s+(?=[A-Z])|\\n")) {
        var mentioned = false
        var met = false
        for (alt in line.splitBy("\\b[Oo][Rr]\\b|;")) {
            val degree = alt.has(DEGREE_WORD) || alt.has(HIGHER)
            val iti = alt.has(ITI)
            val diploma = alt.has("diploma")
            val twelfth = alt.has(TWELFTH)
            val tenth = alt.has(TENTH)
            if (!(degree || iti || diploma || twelfth || tenth)) continue
            mentioned = true
            val (fits, own) = when {
                degree -> false to false
                iti && !(diploma && me.level == "Diploma") -> (me.level == "ITI") to true
                diploma -> (me.level == "Diploma") to true
                twelfth -> (me.level != "10th" && me.level != "ITI") to (me.level == "12th")
                else -> true to (me.level == "10th")
            }
            if (!fits) continue
            if ((iti || diploma) && alt.has(me.otherSubjects) && !alt.has(me.branchRule) && !alt.has(OPEN_STREAM)) {
                otherTrade = true
                continue
            }
            met = true
            val found = when {
                twelfth && alt.has("physics|mathematics|science stream|\\bpcm\\b|commerce stream|with science") ->
                    Degree("check", "Needs a particular 12th stream; confirm yours is accepted")
                !own && !me.showLower -> Degree("no", "Asks for less than your qualification")
                own -> Degree("yes", "Your ${me.level} qualification is accepted", if ((iti || diploma) && alt.has(me.branchRule)) "it" else "any")
                else -> Degree("yes", "A lower qualification than yours is enough", "any")
            }
            // The most specific sentence decides.
            if (best == null || found.status == "check" || best.status == "no") best = found
        }
        if (mentioned && !met) tooHigh = true
    }
    val found = best ?: return when {
        otherTrade -> Degree("no", "Needs a different trade or branch")
        tooHigh -> Degree("no", "Needs a higher qualification than ${me.level}")
        else -> Degree("check", "Qualification not stated clearly")
    }
    return if (tooHigh && found.status == "yes") Degree("check", "Another line asks for more; confirm ${me.level} is enough") else found
}

/** Does my qualification meet this wording? kind: it (my field) / any / "" */
internal fun checkDegree(text: String, name: String, me: Person): Degree {
    val req = dropOptional(text)
    if (me.below) return checkSchool(req, me)
    val alts = req.splitBy("\\bOR\\b|;\\s*or\\b|\\n")
    val itName = name.has(me.field)
    val anyKind = if (itName) "it" else "any"
    /* A postgraduate meets "master's" wording; the subject may still matter. */
    fun needsMaster() = when {
        !me.postgraduate -> Degree("no", "Needs a master's degree or PhD")
        req.has(me.branchRule) || req.has(OPEN_STREAM) -> Degree("yes", "Accepts your postgraduate degree", if (req.has(me.branchRule)) "it" else "any")
        else -> Degree("check", "Needs a particular master's degree; confirm yours is accepted", "any")
    }
    if (req.has("\\bicsi\\b|company secretar")) return Degree("no", "Needs Company Secretary qualification")
    val must = req.find("must (have )?(passed|possess\\w*|hold\\w*|be a)\\b[^.;\\n]{0,40}?(${me.professional})")
    if (must != null && !text.has("\\bOR\\b", "")) return Degree("no", "Needs ${must.groupValues[3]}")

    if (req.has("(b\\.? ?(e|tech)\\b|bachelor\\S*( degree)?)[^;+\\n]{0,30}\\+ *(m\\.? ?(e|tech|sc)\\b|master)") && !text.has("\\bOR\\b", ""))
        return needsMaster()

    /* "Degree from a recognised university" only means any degree if no subject is named. */
    fun plainDegree(a: String) = a.has(OPEN_STREAM) || !(a.has(me.professional) || a.has(me.otherSubjects) || a.has(TECH))

    if (alts.any {
            it.has(ANY_DEGREE) && plainDegree(it) && !it.has("$TECH[^.;]{0,30}\\bin\\b") &&
                !(it.has(HIGHER) && !it.has("bachelor|graduat(e|ion)\\b"))
        }) {
        val extra = alts.filter { it.has(ANY_DEGREE) }
        val all = extra.joinToString(" ")
        val plus = "(\\+|\\band\\b|with|&|followed by)[^.;/]{0,60}("
        val needs = all.find(me.professional)
        if (needs != null && (all.has(me.branchRule) || all.has("engineering|b\\.? ?tech|\\bmca\\b")))
            return Degree("check", "Needs a professional qualification for some streams; confirm ${me.degreeName} is accepted", anyKind)
        if (needs != null && extra.all { it.has("$plus${me.professional})") }) return Degree("no", "Also needs ${needs.value}")
        if (extra.all { it.has(HIGHER) && it.has("$plus$HIGHER)") }) return if (me.postgraduate) needsMaster() else Degree("check", "May also need a master's degree/MBA", "any")
        if (extra.all { subjectBound(it, me) && !it.has(OPEN_STREAM) })
            return if (all.has(me.branchRule)) Degree("yes", "Accepts ${me.branchLabel} degree", "it")
            else Degree("no", "Needs a degree in another subject")
        return Degree("yes", "Any degree is accepted", anyKind)
    }
    if (rx("\\W*(essential qualification:|required qualification:)?\\s*(a )?(full[- ]time )?(master|post[- ]?graduat|m\\.? ?tech)", "i")
            .toPattern().matcher(req).lookingAt() && !req.has("bachelor|b\\.? ?tech|\\bb\\.?e\\b|\\bany\\b"))
        return needsMaster()
    if (!me.tech) {
        val mine = me.courseRule != null && req.has(me.courseRule)
        if (mine) {
            return if (subjectBound(req, me) && !req.has(me.branchRule)) Degree("no", "Needs a degree in another subject")
            else Degree("yes", "Accepts your ${me.course}", if (itName || req.has(me.branchRule)) "it" else "any")
        }
        me.otherCourses.entries.firstOrNull { req.has(it.value) }?.let { return Degree("no", "Needs ${it.key}") }
    }
    val hasTech = me.tech && req.has(TECH)
    if (req.has(me.branchRule) && req.has(BACHELOR) &&
        (hasTech || req.has("(bachelor|degree|graduat)[^.;\\n]{0,80}(${if (me.csit) "computer|information tech" else me.branchRule})"))
    ) return Degree("yes", "Accepts ${me.branchLabel} degree", "it")
    if (hasTech && name.has(me.branchRule)) return Degree("yes", "B.E./B.Tech, and the post covers ${if (me.csit) "IT/CS" else me.fieldName}", "it")
    if (req.has("(bachelor\\S*|graduat\\w*|degree)[^.\\n]{0,20}relevant") && itName)
        return Degree("check", "Says 'relevant degree'; confirm ${me.fieldName} is accepted", "it")
    if (hasTech) {
        if (itName && !name.has(listOf("civil", "mechanical", "electrical").filter { !it.has(me.branchRule) }.joinToString("|", "\\b(", ")\\b"))) return Degree("yes", "B.E./B.Tech accepted for ${if (me.csit) "an IT" else "a ${me.fieldName}"} role", "it")
        if (req.has(me.otherSubjects) || name.has(me.otherSubjects)) {
            if (req.has("relevant|respective|prescribed|post-wise|as applicable") && !(req + name).has(me.otherSubjects))
                return Degree("check", "B.Tech needed; confirm ${me.fieldName} branch is accepted", "any")
            return Degree("no", "Needs a different branch (not ${if (me.csit) "IT/CS" else me.fieldName})")
        }
        return Degree("check", "B.Tech needed; confirm ${me.fieldName} branch is accepted", "any")
    }
    req.find(me.professional)?.let { return Degree("no", "Needs ${it.value}") }
    if (req.sub(HIGHER, " ", "i").replace("'s Degree", "").has(BACHELOR) && !req.has("master\\S* degree")) {
        if (subjectBound(req, me)) return Degree("no", "Needs a degree in another subject")
        if (req.has(LOWER) || req.has("post-wise|as applicable|relevant|per post|listed (stream|discipline|branch)"))
            return Degree("check", "Qualification differs by post; open the notification", anyKind)
        return Degree("yes", "A bachelor's degree is accepted", anyKind)
    }
    if (req.has(HIGHER)) {
        return if (req.has("bachelor|graduation /") && !req.has(me.otherSubjects))
            Degree("check", "Bachelor's or master's; confirm which one is needed", "any")
        else needsMaster()
    }
    if (req.has(LOWER)) return if (me.showLower) Degree("yes", "A lower qualification than yours is enough", "any")
    else Degree("no", "Below degree level (10th/12th/ITI/Diploma)")
    return Degree("check", "Qualification not stated clearly", if (itName) "it" else "")
}

private class Verdict(val role: String, val json: JSONObject, val status: String, val kind: String, val contract: Boolean)

/** A copy of the post with "verdicts" (one per role), "status", "contract" and "it" added. */
fun judgePost(post: JSONObject, profile: JSONObject, today: LocalDate = LocalDate.now()): JSONObject {
    val last = post.text("last_date").takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
    val title = post.text("title")
    val head = "$title | ${post.text("posts")}"
    val body = post.text("body")
    val eligibility = post.text("eligibility_text")
    val qualification = post.text("qualification")
    val experience = post.text("experience")
    val ageText = post.text("age")
    val rolesJson = post.getJSONArray("roles")
    val hasRoles = rolesJson.length() > 0
    val me = Person(profile)
    val blockers = mutableListOf<String>()
    val warns = mutableListOf<String>()

    if (title.has(PRIVATE)) blockers += "Private bank, not a govt job"
    val opening = body.split("\n").take(4).joinToString("\n") + eligibility
    for ((pattern, why) in SPECIAL) {
        if (head.has(pattern) || opening.has(pattern)) {
            // Notices often mix deputation or retired-staff posts with open ones.
            val openToo = (why.startsWith("Deputation") || why.startsWith("For retired")) && body.has("direct recruit|\\(direct\\)")
            if (!openToo) blockers += why
        }
    }
    // age-relaxation lines talk about existing contract staff, not about this job
    val contract = "$head\n$body".split("\n")
        .filter { !it.has("\\bage\\b|relax|likely to be permanent|initially be made") }.joinToString("\n").has(CONTRACT)
    val regular = (post.text("salary") + "\n" + body).has(REGULAR)
    val notes = mutableListOf<String>()
    var onContract = contract
    if (contract && ("$title\n$body".has(
            "\\b(regular|permanent|direct recruitment)\\b[^.\\n]{0,40}(contract|fixed[- ]term|temporary)|" +
                "(contract|fixed[- ]term|temporary)[^.\\n]{0,40}\\b(regular|permanent)\\b"
        ) || body.has("(other|remaining|rest of the) posts[^.\\n]{0,40}direct recruitment"))
    ) {
        onContract = false
        notes += "Has both regular and contract posts; check which one yours is"
    } else if (!contract && !regular) notes += "Post does not say if the job is permanent"

    val where = (head + post.text("location") + post.getJSONArray("labels").strings().joinToString(" ")).lowercase()
    val state = STATES.firstOrNull { it.lowercase() in where }
    val outside = "$head ${post.text("org")}".has(STATE_BODY) && !(me.home != null && head.has(me.home.own))
    if (outside) warns += "State job${if (state != null) " in $state" else ""}${if (me.home != null) " outside ${me.home.short}" else ""}: check local-candidate and language rules"
    if ((head + body).has("(only|exclusively) (for )?(women|female)|(women|female) candidates only")) {
        val gender = profile.text("gender")
        if (gender.isEmpty()) warns += "Some or all posts are only for women"
        else if (gender != "female") blockers += "Only for women"
    }
    post.text("physical_info").find("height[^\\n]{0,60}?(1[4-9]\\d)(?:\\.\\d)? ?cm")?.let {
        val h = it.groupValues[1].toInt()
        if (h > profile.optInt("height_cm", 999)) warns += "Height needed may be $h cm; yours is ${profile.getInt("height_cm")}"
    }

    val roles: List<Pair<String, String>> = if (hasRoles) {
        (0 until rolesJson.length()).map { rolesJson.getJSONArray(it).getString(0) to rolesJson.getJSONArray(it).getString(1) }
    } else {
        val whole = listOf(qualification, if (experience.isEmpty()) "" else "Experience: $experience", eligibility)
            .filter { it.isNotEmpty() }.joinToString("\n")
        listOf(post.text("posts").ifEmpty { title } to whole)
    }

    val many = !hasRoles && head.has("various|multiple|other posts|,.*(,|&| and )")
    val mixed = many || !hasRoles &&
        (qualification + ageText + experience).has("post[- ]?wise|as applicable|as per (the )?post|as per detailed|varies|various")
    val mayRelax = !outside
    val grad = LocalDate.parse(profile.getString("degree_completed"))

    val verdicts = roles.mapIndexed { n, (name, text) ->
        val no = blockers.toMutableList()
        val check = warns.toMutableList()
        val good = mutableListOf<String>()
        val alone = !hasRoles && !many // the headline then describes this one post
        if ((name + if (alone) " $title" else "").has(SENIOR) && !name.has("trainee")) no += "Senior post that needs years of experience"
        if (body.has("(filled|invited|appointment)[^.\\n]{0,80}on deputation") && !body.has("direct recruit"))
            no += "Deputation: only for people already in govt service"
        if (body.has("(open to|invited from|applications from) experienced|experienced (indian nationals|professionals|persons)"))
            check += "The notice asks for experienced people; confirm freshers can apply"
        if ("$title $name".has("consultant")) check += "Consultant posts usually need experience; confirm freshers can apply"
        for ((pattern, why) in SPECIAL) if (name.has(pattern) && why !in no) no += why
        var temporary = onContract
        for ((pattern, why) in NOT_PERMANENT) if (name.has(pattern) || title.has(pattern)) {
            if (why.startsWith("Apprentice") || why.startsWith("Internship")) no += why else temporary = true
        }
        good += notes
        val degree = checkDegree(text, name, me)
        var st = degree.status
        var why = degree.reason
        var kind = degree.kind
        if (!hasRoles && qualification.isNotEmpty()) {
            val second = checkDegree(qualification, name, me)
            if (mixed && st == "no" && second.status != "no" || st == "yes" && second.status == "no" && !text.has(OPEN_STREAM)) {
                if (qualification.has(me.professional) && !mixed) {
                    st = "no"; why = second.reason; kind = ""
                } else {
                    st = "check"; why = "Qualification differs by post; open the notification"; kind = kind.ifEmpty { second.kind }
                }
            }
        }
        if (st != "no" && kind != "it" && name.has(me.otherSubjects) && !name.has(me.field)) {
            if (st == "check" && name.has("engineer")) {
                st = "no"; why = "Post is for a different branch (not ${if (me.csit) "IT/CS" else me.fieldName})"; kind = ""
            } else if (st == "yes" && !text.has(OPEN_STREAM)) {
                good += why
                st = "check"; why = "Role name points to a special subject; confirm your degree is accepted"
            }
        }
        if (!me.below && mixed && st == "no" && qualification.has(ANY_DEGREE)) {
            st = "check"; why = "Qualification differs by post; open the notification"; kind = "any"
        }
        val soft = if (mixed && st != "no") check else no
        when (st) { "yes" -> good; "no" -> no; else -> check } += why

        val req = dropOptional(text)
        var need = yearsNeeded(req)
        if (need == 0.0 && experience.isNotEmpty() && !hasRoles) need = yearsNeeded("Experience: $experience")
        val have = ChronoUnit.DAYS.between(grad, last ?: today) / 365.25
        val years = if (need == Math.floor(need)) need.toInt().toString()
        else String.format(Locale.US, "%.6f", need).trimEnd('0')
        if (need > have) soft += "Needs $years+ years of experience after degree"
        else if (need > 0) check += "Needs $years year(s) of relevant experience; you have about ${String.format(Locale.US, "%.1f", have)}"
        else if (req.has("experience") && !req.has("no (prior )?experience") ||
            qualification.has("\\+ ?(relevant )?experience|prescribed experience")
        ) check += "Mentions experience; confirm how much is needed"

        var age = checkAge(if (text.has("\\bage\\b|born")) text else ageText.ifEmpty { eligibility }, profile, last, mayRelax)
        if (age.first == "unknown") age = checkAge("$ageText\n$eligibility", profile, last, mayRelax)
        when (age.first) { "yes" -> good; "no" -> soft; else -> check } += age.second

        if (body.has("short service|\\bSSC (men|women)|\\(SSC\\)") && head.has("army|navy|air force|cds|afcat|coast"))
            good += "Note: Short Service entries are fixed-term first; choose a permanent commission if offered"
        if (st == "yes" && " & " in name && text.has("post[- ]?wise") && subjectBound(text, me))
            check += "The notice joins several posts; confirm which one takes your degree"
        if ((name + title).has("teacher|\\b[tp]gt\\b|assistant master|\\bprt\\b")) check += "Teaching job: usually needs B.Ed/TET"
        for ((pattern, level, reason) in SKILL_NEEDS) {
            if (!req.has(pattern)) continue
            if (level == "gate") {
                if (profile.isNull("gate_qualified")) check += "Needs a GATE score (tell me if you have one)"
                else if (!profile.getBoolean("gate_qualified")) no += "Needs a valid GATE score"
            } else {
                val partial = mixed || req.has("several posts|some posts|or computer")
                (if (level == "no" && !partial) no else check) += reason
            }
        }
        val status = if (no.isNotEmpty()) "no" else if (check.isNotEmpty()) "check" else "yes"
        Verdict(
            name,
            JSONObject().put("n", n).put("role", name).put("requirement", text.first_(1200)).put("kind", kind)
                .put("status", status).put("contract", temporary)
                .put("reasons", JSONArray((no.ifEmpty { check }).distinct())).put("good", JSONArray(good)),
            status, kind, temporary,
        )
    }.sortedWith(compareBy({ listOf("yes", "check", "no").indexOf(it.status) }, { it.kind != "it" }))

    val out = JSONObject()
    for (key in post.keys()) if (key != "body" && key != "roles" && key != "eligibility_text") out.put(key, post.get(key))
    val fits = verdicts.filter { it.status == verdicts[0].status }
    return out.put("verdicts", JSONArray(verdicts.map { it.json }))
        .put("status", verdicts[0].status)
        .put("contract", fits.all { it.contract })
        .put("it", fits.any { it.kind == "it" || it.role.has(me.field) })
}
