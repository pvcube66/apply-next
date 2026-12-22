package app.applynext.core

import org.json.JSONObject
import java.time.LocalDate

// Answers that any unrelated line would also produce, so no line can be pointed at for them.
private val NOWHERE = setOf("Qualification not stated clearly", "Age limit not stated clearly")

/**
 * The line of the post behind one reason, or null. A line is only returned when it
 * leads to that reason by itself, so nothing is guessed.
 */
fun sourceLine(reason: String, role: String, requirement: String, ageText: String, lastDate: LocalDate?, profile: JSONObject): String? {
    if (reason in NOWHERE) return null
    fun linesOf(text: String) = text.splitBy("\\n|(?<=[.;])\\s+(?=[A-Z])").map { it.trim() }.filter { it.isNotEmpty() }
    val lines = linesOf(requirement)
    val kept = linesOf(dropOptional(requirement)) // "desirable" lines never decide anything
    return when {
        reason.startsWith("Age ") || reason.startsWith("Birth date") ->
            (lines + linesOf(ageText)).firstOrNull { line ->
                line.has("\\bage\\b|\\baged\\b|born|years") &&
                    listOf(true, false).any { checkAge(line, profile, lastDate, it).second == reason }
            }
        reason.startsWith("Mentions experience") -> kept.firstOrNull { it.has("experience") }
        reason.startsWith("Needs") && reason.contains("experience") -> kept.firstOrNull { yearsNeeded(it) > 0 }
        else -> {
            val skill = SKILL_NEEDS.firstOrNull { (pattern, level, why) ->
                if (level == "gate") reason.contains("GATE") && pattern.isNotEmpty() else why == reason
            }
            if (skill != null) kept.firstOrNull { it.has(skill.first) }
            else {
                val me = Person(profile)
                kept.firstOrNull { checkDegree(it, role, me).reason == reason }
            }
        }
    }
}
