package app.applynext.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.AppViewModel
import app.applynext.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(label: String, options: List<Pair<String, T>>, selected: T, onPick: (T) -> Unit) {
    Text(label, color = Dim, fontSize = 13.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (text, value) ->
            Pill(text, value == selected) { onPick(value) }
        }
    }
}

/** Like [Choice], but any number can be on. One always stays on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(label: String, options: List<String>, selected: List<String>, onPick: (List<String>) -> Unit) {
    Text(label, color = Dim, fontSize = 13.sp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { value ->
            val on = value in selected
            Pill(value, on, tick = true) {
                if (!on) onPick(selected + value) else if (selected.size > 1) onPick(selected - value)
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, tick: Boolean = false, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Ink else Bg, label = "pill")
    val fg by animateColorAsState(if (on) Color.White else Ink, label = "pill-text")
    Row(Modifier.press(onClick).clip(CircleShape).background(bg).animateContentSize().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (tick && on) Icon(Icons.Outlined.Check, null, tint = fg, modifier = Modifier.padding(end = 5.dp).size(14.dp))
        Text(text, color = fg, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: String, years: IntRange, opensAt: Int, onPick: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val date = runCatching { LocalDate.parse(value) }.getOrNull()
    Text(label, color = Dim, fontSize = 13.sp)
    OutlinedButton({ picking = true }) {
        Text(date?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)) ?: "Choose date", color = Ink)
    }
    if (!picking) return
    val start = date ?: LocalDate.of(opensAt, 1, 1)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        initialDisplayedMonthMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = years,
    )
    DatePickerDialog(
        onDismissRequest = { picking = false },
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                picking = false
            }) { Text("Save") }
        },
        dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
    ) { DatePicker(state) }
}

private fun JSONObject.boolOrNull(key: String): Boolean? = if (isNull(key)) null else optBoolean(key)

/** Everything the job rules need to know about the person. */
@Composable
fun ProfileForm(vm: AppViewModel) {
    val p = vm.profile
    fun set(key: String, value: Any?) = vm.updateProfile { it.put(key, value ?: JSONObject.NULL) }
    var name by remember { mutableStateOf(p.optString("name")) }
    var height by remember { mutableStateOf(p.optString("height_cm")) }
    val me = Person(p)
    val level = p.optString("level")
    val year = LocalDate.now().year

    OutlinedTextField(name, { name = it; set("name", it) }, label = { Text("Your name") }, singleLine = true,
        shape = RoundedCornerShape(16.dp))
    DateField("Date of birth", p.optString("dob"), 1960..year - 14, year - 22) { set("dob", it) }
    Choice("Highest qualification", LEVELS.map { it to it }, level) { set("level", it) }
    val degreeLevel = level == "Graduate" || level == "Postgraduate"
    val courses = coursesOf(p)
    if (degreeLevel) Choices("Degree (pick every one you have)", COURSES, courses) { picked ->
        // The older single fields follow the first pick. Branches are pinned to their degree before that can change.
        val branches = JSONObject(p.optJSONObject("branches")?.toString() ?: "{}")
        courses.forEach { c -> branchesOf(p, c).takeIf { it.isNotEmpty() }?.let { branches.put(c, JSONArray(it)) } }
        vm.updateProfile {
            it.put("courses", JSONArray(picked)).put("course", picked.first()).put("branches", branches)
                .put("branch", branches.optJSONArray(picked.first())?.optString(0) ?: "")
        }
    }
    if (level.isNotEmpty()) courses.filter { needsBranch(level, it) }.forEach { course ->
        val picked = branchesOf(p, course).ifEmpty { listOf(if (course == "B.E./B.Tech") CSIT else "Other") }
        // A stand-in "Other" shown before anything was picked gives way to the first real pick.
        val standIn = branchesOf(p, course).isEmpty() && picked == listOf("Other")
        Choices(if (degreeLevel) "$course: branch or main subject" else "Branch or trade (pick every one you have)", BRANCHES, picked) { chosen ->
            val next = if (standIn && chosen.size > 1) chosen - "Other" else chosen
            val branches = JSONObject(p.optJSONObject("branches")?.toString() ?: "{}").put(course, JSONArray(next))
            vm.updateProfile {
                it.put("branches", branches)
                if (course == courses.first()) it.put("branch", next.first())
            }
        }
    }
    DateField("Date you completed it", p.optString("degree_completed"), 1975..year + 1, year - 1) { set("degree_completed", it) }

    var states by remember { mutableStateOf(false) }
    Text("Home state", color = Dim, fontSize = 13.sp)
    Box {
        OutlinedButton({ states = true }) { Text(me.state.ifEmpty { "Choose state" }, color = Ink) }
        DropdownMenu(states, { states = false }) {
            STATE_INFO.keys.forEach { s -> DropdownMenuItem({ Text(s) }, { set("state", s); states = false }) }
        }
    }

    Choice("Category", listOf("General", "EWS", "OBC-NCL", "SC", "ST").map { it to it }, p.optString("category")) { set("category", it) }
    Choice("Gender", listOf("Male" to "male", "Female" to "female", "Not set" to null), p.optString("gender").takeIf { !p.isNull("gender") }) {
        set("gender", it)
    }
    if (degreeLevel && "B.E./B.Tech" in courses) Choice("Do you have a GATE score?", listOf("Yes" to true, "No" to false, "Not set" to null), p.boolOrNull("gate_qualified")) {
        set("gate_qualified", it)
    }
    OutlinedTextField(
        height, { v ->
            height = v.filter(Char::isDigit).take(3)
            height.toIntOrNull()?.takeIf { it in 100..230 }?.let { set("height_cm", it) }
        },
        label = { Text("Height in cm (optional)") }, singleLine = true, shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    Choice("Also show jobs that need less than your qualification?", listOf("Yes" to true, "No" to false), me.showLower) {
        set("show_lower", it)
    }
}

/** Asked once, when the app does not know enough to match jobs. */
@Composable
fun Setup(vm: AppViewModel, onDone: () -> Unit) {
    val p = vm.profile
    val ready = p.has("dob") && p.has("level") && p.has("degree_completed")
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().verticalScroll(rememberScrollState())
        .navigationBarsPadding().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("About you", fontSize = 28.sp, fontWeight = FontWeight.W600)
        Text("This stays on your phone. It is used only to pick the jobs you can apply for.", color = Dim, fontSize = 14.sp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White).animateContentSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) { ProfileForm(vm) }
        Button(onDone, Modifier.fillMaxWidth().height(56.dp), enabled = ready) { Text("Show my jobs") }
        if (!ready) Text("Pick your date of birth, qualification and completion date to continue.", color = Dim,
            fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
