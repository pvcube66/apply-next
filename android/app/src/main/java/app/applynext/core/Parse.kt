/** Turns one raw post into structured, plain data. */
package app.applynext.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

private val MONTHS = "jan feb mar apr may jun jul aug sep oct nov dec".split(" ").withIndex().associate { it.value to it.index + 1 }

fun stripTags(s: String) = unescape(s.sub("<[^>]+>", " ")).sub("\\s+", " ").strip_()

/** HTML to readable lines. Headings start with "## ", table rows with "| ". */
fun toLines(content: String): List<String> {
    var c = content.sub("<(script|style)\\b.*?</\\1>|<!--.*?-->", "", "is").sub("\\s+", " ")
    c = rx("<tr\\b[^>]*>(.*?)</tr>", "is").replace(c) { m ->
        val cells = rx("<t[dh]\\b[^>]*>(.*?)</t[dh]>", "is").findAll(m.groupValues[1]).map { stripTags(it.groupValues[1]) }.toList()
        if (cells.any { it.isNotEmpty() }) "\n| " + cells.joinToString(" | ") + "\n" else "\n"
    }
    c = c.sub("</?table\\b[^>]*>", "\n@@table\n", "i")
    c = c.sub("<h[1-6]\\b[^>]*>", "\n## ", "i")
    c = c.sub("</?(p|div|li|ul|ol|h[1-6])\\b[^>]*>|<br\\s*/?>", "\n", "i")
    return c.split("\n").map(::stripTags).filter { it.isNotEmpty() && it != "##" && it != "|" }
}

/** All dates in a string, in order of appearance. */
fun findDates(s: String): List<LocalDate> {
    val found = mutableListOf<IntArray>()
    rx("\\b(\\d{1,2})[-./](\\d{1,2})[-./](20\\d\\d)\\b").findAll(s).forEach {
        val (d, m, y) = it.destructured
        found += intArrayOf(it.range.first, y.toInt(), m.toInt(), d.toInt())
    }
    rx("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+([A-Za-z]{3})[a-z]*\\.?,?\\s+(20\\d\\d)\\b").findAll(s).forEach {
        val (d, name, y) = it.destructured
        MONTHS[name.lowercase()]?.let { m -> found += intArrayOf(it.range.first, y.toInt(), m, d.toInt()) }
    }
    return found.sortedWith(compareBy<IntArray>({ it[0] }, { it[1] }, { it[2] }, { it[3] }))
        .mapNotNull { runCatching { LocalDate.of(it[1], it[2], it[3]) }.getOrNull() }
}

private val LIST_PAGE =
    "^(latest|top all india|free job alert|employment news|upcoming|earn money|govt jobs|government jobs|" +
    "state wise|sports quota recruitment 20\\d\\d - latest|graduate govt|metro rail jobs|paramedical jobs|" +
    "young professional recruitment|\\d{1,2} \\w+ 20\\d\\d closing)|\\b(jobs|vacanc(y|ies)|openings) (open now|list)\\b|" +
    "vacancies open|vacancies opening"

private val GENERIC_LABEL =
    "^(\\W*)(educational?|essential|minimum|maximum|desirable|preferred|preferential|age|upper age|experience|" +
    "post[- ]qualification|nationality|citizenship|note|important|graduation|degree|general|other|others|obc|sc|st|" +
    "option|male|female|computer literacy|typing|languages?|qualifications?|academic|eligib|cut-?off|crucial|" +
    "subject-wise|sports qual|for ex-|medical|physical|marital|reservation|application|selection|\\d+th|10th|12th|" +
    "graduate$|bachelor|master|any |candidates?|unreserved|vacanc|place of|contract|nature of|salary|pay|" +
    "discipline|relaxation|gate|certif|last date|date|total|mode|job|criteria|particulars|category|or$|and$|" +
    "law degree|knowledge|skills?|areas?|additional|relevant|who can|local|two-wheeler|order of|mandatory|provisional|common|domicile|cultural|route |only|who|how|dob|date)"

private val QUAL =
    "degree|graduat|b\\.? ?tech|b\\.? ?e\\.|\\bbe\\b|diploma|\\biti\\b|10th|12th|matric|intermediate|mbbs|ph\\.? ?d|master|" +
    "\\bmba\\b|\\bmca\\b|\\bca\\b|\\bllb\\b|b\\.? ?sc|b\\.? ?com|nursing|years?.{0,40}experience"

private fun cells(line: String) = if (line.startsWith("| ")) line.substring(2).split(" | ").map { it.strip_() } else null

/** Two-column "key | value" rows. The first value for a key wins. */
private fun overview(lines: List<String>): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (line in lines) {
        val c = cells(line) ?: continue
        if (c.size >= 2 && c[0].chars in 3..59) out.getOrPut(c[0].lowercase().trim(' ', ':')) { c.drop(1).joinToString(" | ") }
    }
    return out
}

private fun pick(ov: Map<String, String>, vararg patterns: String): String {
    for (p in patterns) for ((k, v) in ov) if (k.has(p, "")) return v
    return ""
}

private class Section(val heading: String?, val body: MutableList<String> = mutableListOf())

/** Headed blocks of lines. FAQ blocks are dropped because they repeat the post. */
private fun sections(lines: List<String>): List<Pair<String, List<String>>> {
    val out = mutableListOf<Section>()
    var current = Section("")
    var faq = false
    for (line in lines) {
        if (line.startsWith("## ")) {
            val h = line.substring(3)
            if (h.has("faq|frequently asked")) faq = true
            else if (faq && !h.endsWith("?") && !rx("\\W*(\\d+\\.|q\\d*)", "i").toPattern().matcher(h).lookingAt()) faq = false
            out += current
            current = Section(if (faq || h.endsWith("?")) null else h)
        } else current.body += line
    }
    out += current
    return out.mapNotNull { s -> s.heading?.takeIf { s.body.isNotEmpty() }?.let { it to s.body } }
}

private typealias Sections = List<Pair<String, List<String>>>

private fun sectionText(secs: Sections, pattern: String, limit: Int = 2500): String =
    secs.filter { it.first.has(pattern) }.flatMap { s -> s.second.filter { it != "@@table" } }
        .distinct().joinToString("\n") { if (it.startsWith("| ")) it.substring(2) else it }.first_(limit)

/** (role name, requirement text) when a post spells out rules per role. */
private fun findRoles(secs: Sections): List<Pair<String, String>> {
    val roles = LinkedHashMap<String, String>()
    fun add(raw: String, text: String) {
        val name = raw.sub("^\\W*(\\d+[.)]\\s*)?(for\\s+)?", "", "i").trim(' ', ':', '–', '-')
        if (name.chars in 4..169 && text.isNotEmpty()) roles[name] = ((roles[name] ?: "") + "\n" + text).strip_()
    }

    // 1. tables with a qualification column
    for ((_, body) in secs) {
        var header: List<String>? = null
        for (line in body) {
            val c = cells(line)
            if (c == null) { header = null; continue }
            val h = header
            if (h == null) { header = c; continue }
            if (h.size < 2 || c.size != h.size) continue
            if (h.none { it.has("qualif|eligib") }) continue
            val nameAt = h.indexOfFirst {
                it.has("post|position|designation|discipline|trade|group|role") && !it.has("qualif|code|no\\b|vacan|posts$")
            }
            if (nameAt < 0 || !c.joinToString(" ").has(QUAL)) continue
            add(c[nameAt], h.indices.filter { it != nameAt }.joinToString("\n") { "${h[it]}: ${c[it]}" })
        }
    }
    if (roles.isNotEmpty()) return roles.toList()

    // 2. eligibility section lines
    for ((heading, body) in secs) {
        if (!heading.has("eligib|qualif")) continue
        var current: String? = null
        for (line in body) {
            if (line == "@@table" || line.startsWith("| ")) { current = null; continue }
            val numbered = line.find("^\\d+[.)]\\s+([A-Z][^:]{3,120})$", "")
            val m = line.find("^([^:]{4,160}):\\s*(.*)$", "")
            if (numbered != null) {
                current = numbered.groupValues[1]
                roles.getOrPut(current) { "" }
            } else if (m != null && !m.groupValues[1].has(GENERIC_LABEL) && (m.groupValues[2].has(QUAL) || m.groupValues[2].isEmpty())) {
                if (m.groupValues[2].isNotEmpty()) {
                    add(m.groupValues[1], m.groupValues[2])
                    current = null
                } else current = m.groupValues[1]
            } else if (!current.isNullOrEmpty()) add(current, line)
        }
    }
    return roles.toList().filter { it.second.has(QUAL) }
}

/** Feed entry to a post, or null for round-up and list pages. */
fun parsePost(entry: JSONObject): JSONObject? {
    fun t(o: JSONObject, key: String) = o.getJSONObject(key).getString("\$t")
    val title = stripTags(t(entry, "title"))
    if (title.has(LIST_PAGE)) return null
    val content = entry.optJSONObject("content")?.optString("\$t") ?: ""
    val lines = toLines(content)
    val ov = overview(lines)
    if (pick(ov, "^post names?$|^posts?$|^name of (the )?posts?$|^exam name|qualif", "^age").isEmpty()) return null
    val secs = sections(lines)

    var last = if (title.has("last date|up to|interview")) findDates(title.replace("/", "-")).lastOrNull() else null
    if (last == null) last = findDates(
        pick(ov, "^(last|closing) date (for |to |of )?(online |apply|submi|receipt|appl)", "^(last|closing) date")
    ).lastOrNull()

    val byUrl = LinkedHashMap<String, String>()
    rx("<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", "is").findAll(content).forEach {
        val href = it.groupValues[1]
        val text = stripTags(it.groupValues[2])
        if (text.isNotEmpty() && href.startsWith("http") && !href.has("indgovtjobs|whatsapp|t\\.me/|telegram", ""))
            byUrl[unescape(href)] = text.first_(80)
    }
    fun link(p: String) = byUrl.entries.firstOrNull { it.value.has(p) }?.key ?: ""
    val body = secs.flatMap { it.second }
    val centres = body.filter { it.has("(exam\\w*|test) (cent(re|er)s?|cit(y|ies))") }
        .map { if (it.startsWith("| ")) it.substring(2) else it }.distinct()

    val labels = entry.optJSONArray("category")
    val links = entry.optJSONArray("link")
    return JSONObject()
        .put("id", t(entry, "id").split("post-").last())
        .put("title", title.sub("\\s*[|–-]?\\s*Last Date.*$", "").strip_())
        .put("url", links?.objects()?.firstOrNull { it.getString("rel") == "alternate" }?.getString("href") ?: "")
        .put("published", t(entry, "published"))
        .put("updated", t(entry, "updated"))
        .put("dates_pending", last == null && lines.joinToString("\n")
            .has("(last date|closing)[^\\n]{0,40}to be (notified|announced)|dates? will be (announced|notified)"))
        .put("labels", JSONArray(labels?.objects()?.map { it.getString("term") } ?: emptyList<String>()))
        .put("last_date", last?.toString() ?: JSONObject.NULL)
        .put("org", pick(ov, "^organi[sz]ation"))
        .put("posts", pick(ov, "^post names?$", "^name of (the )?posts?$", "^exam name"))
        .put("vacancies", pick(ov, "^total (vacanc|post)", "^(no\\.? of )?vacanc"))
        .put("salary", pick(ov, "salary", "^pay", "remuneration|stipend|emolument|ctc"))
        .put("location", pick(ov, "location|place of posting"))
        .put("fee", pick(ov, "application fee|exam(ination)? fee|^fee"))
        .put("selection", pick(ov, "selection (process|procedure|mode)|mode of selection"))
        .put("age", pick(ov, "^(upper |maximum )?age( limit)?\\b"))
        .put("qualification", pick(ov, "qualif"))
        .put("experience", pick(ov, "^experience"))
        .put("notification", link("notification|advertisement"))
        .put("apply", link("apply|registration|application form"))
        .put("exam_info", sectionText(secs, "selection|exam|syllabus|scheme|pattern"))
        .put("links", JSONArray(byUrl.entries.take(12).map { JSONArray().put(it.value).put(it.key) }))
        .put("dates_info", sectionText(secs, "important dates|exam date|schedule", 1500))
        .put("pattern_info", sectionText(secs, "pattern|scheme|syllabus", 5000))
        .put("centres_info", centres.joinToString("\n").first_(900))
        .put("fee_info", sectionText(secs, "fee", 900))
        .put("eligibility_text", sectionText(secs, "eligib|qualif|age limit|age relax", 9000))
        .put("physical_info", body.filter { it.has("\\bheight\\b|\\bchest\\b") }.distinct().joinToString("\n").first_(900))
        .put("roles", JSONArray(findRoles(secs).map { JSONArray().put(it.first).put(it.second) }))
        .put("body", body.filter { it != "@@table" }.joinToString("\n"))
}
