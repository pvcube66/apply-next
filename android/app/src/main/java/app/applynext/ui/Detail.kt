package app.applynext.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.AppViewModel
import app.applynext.Job
import app.applynext.Mark
import app.applynext.Role
import app.applynext.core.sourceLine
import app.applynext.core.variants
import kotlin.math.roundToInt

/** Fades and slides a block in, a little later for each step. */
@Composable
private fun Appear(step: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(360, delayMillis = 60 * step)) }
    Box(Modifier.graphicsLayer {
        alpha = a.value
        translationY = (1 - a.value) * 40
        compositingStrategy = CompositingStrategy.ModulateAlpha // fades without a buffer of its own
    }) { content() }
}

@Composable
private fun countUp(target: Int): Int {
    val a = remember { Animatable(0f) }
    LaunchedEffect(target) { a.animateTo(target.toFloat(), tween(700)) }
    return a.value.roundToInt()
}

@Composable
private fun Stat(value: String, label: String, dark: Boolean = false) {
    Column(
        Modifier.height(72.dp).padding(4.dp).clip(RoundedCornerShape(26.dp)).background(if (dark) Ink else Color.Transparent)
            .widthIn(min = 100.dp).padding(horizontal = 14.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.W600, color = if (dark) Color.White else Ink, maxLines = 1)
        Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = if (dark) Color.White.copy(alpha = .7f) else Dim, maxLines = 1)
    }
}

@Composable
fun DetailScreen(vm: AppViewModel, job: Job, onBack: () -> Unit) {
    val context = LocalContext.current
    val mark = vm.marks[job.id]
    var page by androidx.compose.runtime.saveable.rememberSaveable(job.id) { mutableIntStateOf(0) }
    var reading by androidx.compose.runtime.saveable.rememberSaveable(job.id) { mutableIntStateOf(0) }
    var burst by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    if (scroll.value < 500) LightStatusIcons()

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).imePadding()) {
            // Clipped here, so the slower-moving photo never shows behind the cards below it.
            val from = LocalShared.current?.opened.orEmpty()
            Box(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))) {
                Photo(job.photo, Modifier.fillMaxSize().travels(from.ifEmpty { "none" }).graphicsLayer { translationY = scroll.value * .4f }, pick = job.id)
                Row(Modifier.aboveTravel().fillMaxWidth().statusBarsPadding().padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    CircleButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", background = Color.White, onClick = onBack)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (job.lastDate != null && !job.closed) CircleButton(Icons.Outlined.Event, "Add last date to calendar",
                            background = Color.White) { context.addToCalendar(job) }
                        CircleButton(Icons.Outlined.Share, "Share", background = Color.White) { context.share(job) }
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).aboveTravel().padding(22.dp)) {
                    if (job.org.isNotEmpty()) Text(job.org, color = Color.White.copy(alpha = .85f), fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(job.name, color = Color.White, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.W600,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Chip(job.leftText() + (if (job.lastDate != null) "  ·  " + job.dateText() else "") +
                        (if (job.contract) "  ·  Contract" else ""), Ink, Color.White)
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Appear(0) {
                    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color.White).padding(5.dp)) {
                        listOf("Overview", "Prepare", "Official", "Notes").forEachIndexed { i, label ->
                            val on = page == i
                            val bg by animateColorAsState(if (on) Ink else Color.Transparent, label = "page-tab")
                            val fg by animateColorAsState(if (on) Color.White else Dim, label = "page-text")
                            Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).background(bg).press { page = i },
                                Alignment.Center) { Text(label, color = fg, fontSize = 14.sp, maxLines = 1) }
                        }
                    }
                }
                Appear(1) {
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        LiquidRow {
                            val days = job.daysLeft()
                            val posts = Regex("\\d[\\d,]*").find(job.vacancies)?.value?.replace(",", "")?.toIntOrNull()
                            Stat(if (days == null || days < 0) "—" else if (days == 0L) "Today" else "${countUp(days.toInt())}",
                                when { (days ?: 0L) < 0 -> "closed"; days == 0L -> "last day"; days == null -> "no date"; else -> "days left" },
                                dark = days != null && days in 0..3)
                            Stat(posts?.let { "${countUp(it)}" } ?: "—", "vacancies")
                            Stat("${countUp(job.roles.count { it.status != "no" })}", "roles for you", dark = true)
                        }
                    }
                }
                AnimatedContent(page, transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    slideInHorizontally(tween(280)) { way * it } togetherWith slideOutHorizontally(tween(280)) { -way * it }
                }, label = "page") { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (p) {
                            0 -> DetailsPage(vm, job)
                            1 -> PreparePage(job)
                            2 -> OfficialPage(job) { reading = it }
                            else -> NotesPage(vm, job)
                        }
                    }
                }
                Spacer(Modifier.height(180.dp))
            }
        }

        // Once the photo has scrolled away, nothing slides under the clock.
        if (scroll.value >= 500) Box(Modifier.fillMaxWidth().background(Bg).statusBarsPadding().height(4.dp))

        // Actions stay within thumb reach.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Bg).navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                Mark.entries.forEach { m ->
                    val on = mark == m
                    val bg by animateColorAsState(if (on) (if (m == Mark.APPLIED) Teal else Ink) else Color.White, label = "mark")
                    Box(Modifier.weight(1f).height(40.dp).press {
                        vm.setMark(job, if (on) null else m)
                        if (!on && m == Mark.APPLIED) burst++
                    }.clip(CircleShape).background(bg), Alignment.Center) {
                        Text(if (on && m == Mark.APPLIED) "Applied!" else m.label, fontSize = 12.sp,
                            color = if (on) Color.White else Ink, maxLines = 1)
                    }
                }
            }
            val link = job.apply.ifEmpty { job.notification.ifEmpty { job.url } }
            val main by animateColorAsState(if (mark == Mark.APPLIED) Teal else Ink, label = "apply")
            LiquidRow(color = main, gap = 4.dp, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Box(Modifier.width(250.dp).height(58.dp).press { context.openLink(link) }, Alignment.Center) {
                    Text(if (job.apply.isNotEmpty()) "Open apply page" else "Open notification", color = Color.White, fontSize = 16.sp)
                }
                CircleButton(Icons.Outlined.Info, "Read the full post", size = 58.dp, tint = Color.White) { context.openLink(job.url) }
            }
        }
        PetalBurst(burst)
    }
    if (reading > 0) NoticeReader(job, reading) { reading = 0 }
}

@Composable
internal fun InfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White).animateContentSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.W600)
        content()
    }
}

@Composable
private fun Line(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Dim, fontSize = 13.sp, modifier = Modifier.width(92.dp))
        Text(value, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RoleItem(vm: AppViewModel, job: Job, role: Role) {
    var open by remember(role) { mutableStateOf(false) }
    val (tag, color) = when (role.status) { "yes" -> "Eligible" to Teal; "check" -> "Check once" to Amber; else -> "Not eligible" to Coral }
    val reasons = role.reasons + role.good
    // Worked out only for a role that is opened.
    val sources = remember(role, open, vm.profile) {
        if (!open) emptyMap() else reasons.associateWith {
            runCatching {
                variants(vm.profile).firstNotNullOfOrNull { me -> sourceLine(it, role.name, role.requirement, job.age, job.lastDate, me) }
            }.getOrNull()
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bg).press { open = !open }.animateContentSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(tag, color = color, fontSize = 12.sp, fontWeight = FontWeight.W600)
        Text(role.name, fontSize = 14.sp, fontWeight = FontWeight.W500)
        reasons.forEach { reason ->
            Text("• $reason", color = Dim, fontSize = 12.sp)
            sources[reason]?.let { Text("“$it”", color = Ink, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp)) }
        }
        if (role.requirement.isNotBlank()) {
            if (open) Text("The rule as read from the post", color = Faint, fontSize = 11.sp)
            Text(if (open) role.requirement else "Tap to see why", color = if (open) Ink else Faint, fontSize = 12.sp)
        }
    }
}

/** Lets the user overrule the app, and report the mistake. */
@Composable
private fun Correction(vm: AppViewModel, job: Job) {
    val context = LocalContext.current
    val moved = job.status != job.appStatus
    InfoCard("Is this right?") {
        Text(
            if (moved) "You moved this job to " + (if (job.status == "yes") "For you" else "Rejected") + ". The app had said " +
                when (job.appStatus) { "yes" -> "you are eligible."; "check" -> "to check once."; else -> "you are not eligible." }
            else "If the app got it wrong, move the job yourself. Check the official notification first.",
            color = Dim, fontSize = 13.sp,
        )
        @Composable
        fun choice(label: String, onClick: () -> Unit) =
            OutlinedButton(onClick, Modifier.fillMaxWidth().height(48.dp)) { Text(label, color = Ink) }
        if (moved) choice("Undo") { vm.move(job, null) }
        else {
            if (job.status != "yes") choice("I can apply: move to For you") { vm.move(job, "yes") }
            if (job.status != "no") choice("I can't apply: move to Rejected") { vm.move(job, "no") }
        }
        TextButton({ context.openLink(reportLink(job)) }, Modifier.fillMaxWidth()) { Text("Report a wrong result on GitHub", color = Dim) }
    }
}

/** A half-written GitHub issue. It carries only what is public about the job, nothing about the user. */
private fun reportLink(job: Job): String {
    val body = "Job: ${job.url}\nThe app said: ${job.appStatus}\n\nMy qualification (no personal details):\nWhat I expected:\n"
    return "https://github.com/pvcube66/apply-next/issues/new?title=" + android.net.Uri.encode("Wrong result: ${job.name}") +
        "&body=" + android.net.Uri.encode(body)
}

@Composable
private fun DetailsPage(vm: AppViewModel, job: Job) {
    InfoCard("Key facts") {
        Line("Last date", job.dateText())
        Line("Salary", job.salary)
        Line("Fee", job.fee)
        Line("Selection", job.selection)
        Line("Location", job.location)
        Line("Age", job.age)
    }
    val mine = job.myRoles
    val others = job.roles.filter { it.status != job.appStatus }
    var all by remember(job.id) { mutableStateOf(false) }
    InfoCard(if (job.appStatus == "no") "Why not" else "Your roles") {
        mine.take(if (all) mine.size else 4).forEach { RoleItem(vm, job, it) }
        if (all) others.forEach { RoleItem(vm, job, it) }
        val hidden = mine.size - minOf(mine.size, 4) + others.size
        if (hidden > 0) TextButton({ all = !all }) { Text(if (all) "Show less" else "Show $hidden more roles", color = Ink) }
    }
    Correction(vm, job)
    Text("Read from a blog post, not the official rules. Confirm in the official notification before paying a fee.",
        color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun PreparePage(job: Job) {
    val context = LocalContext.current
    val steps = job.selection.split(Regex("\\+|→|,|;|\\bfollowed by\\b")).map { it.trim() }.filter { it.length > 2 }
    if (steps.isNotEmpty()) InfoCard("Stages") {
        steps.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Ink), Alignment.Center) {
                    Text("${i + 1}", color = Color.White, fontSize = 13.sp)
                }
                Text(step, fontSize = 14.sp)
            }
        }
    }
    if (job.feeInfo.isNotBlank()) InfoCard("Fee details") { Text(job.feeInfo, fontSize = 13.sp, lineHeight = 20.sp) }
    if (job.physicalInfo.isNotBlank()) InfoCard("Physical standards") { Text(job.physicalInfo, fontSize = 13.sp, lineHeight = 20.sp) }
    val name = job.name
    listOf("Previous year papers" to "previous year question paper pdf", "Mock tests" to "free mock test",
        "Videos on syllabus" to "syllabus preparation video").forEach { (label, query) ->
        OutlinedButton(
            { context.openLink("https://www.google.com/search?q=" + android.net.Uri.encode("$name $query")) },
            Modifier.fillMaxWidth().height(48.dp),
        ) { Text("Search: $label", color = Ink) }
    }
}

@Composable
private fun NotesPage(vm: AppViewModel, job: Job) {
    var note by remember(job.id) { mutableStateOf(vm.store.note(job.id)) }
    InfoCard("My notes") {
        TextField(
            note, { note = it; vm.store.setNote(job.id, it) }, Modifier.fillMaxWidth().heightIn(min = 180.dp),
            placeholder = { Text("Application number, password hint, exam city, study plan…") },
            colors = TextFieldDefaults.colors(focusedContainerColor = Bg, unfocusedContainerColor = Bg,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
            shape = RoundedCornerShape(20.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Check, null, tint = Teal, modifier = Modifier.size(16.dp))
            Text("Saved on this phone as you type", color = Dim, fontSize = 12.sp)
        }
    }
}
