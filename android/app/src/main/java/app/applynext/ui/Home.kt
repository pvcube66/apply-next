package app.applynext.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.AppViewModel
import app.applynext.Job
import app.applynext.Mark
import java.time.LocalTime

/** What the field chip is called: "IT", or "Your field" for other subjects. */
val LocalField = androidx.compose.runtime.staticCompositionLocalOf { "IT" }

enum class Filter(val label: String) { FOR_YOU("For you"), IT("IT"), CHECK("Check once"), CLOSING("This week"), CONTRACT("Contract"), REJECTED("Rejected") }

// Anything about to close comes first, then IT jobs, then by date.
private val byPriority = compareByDescending<Job> { (it.daysLeft() ?: 9999L) <= 3L }.thenBy { it.contract }.thenByDescending { it.isIt }
    .thenBy { it.daysLeft() ?: 9999L }

private fun List<Job>.filtered(f: Filter, query: String, marks: Map<String, Mark>): List<Job> {
    val open = filter { !it.closed && marks[it.id] != Mark.SKIP }
    val base = when (f) {
        Filter.FOR_YOU -> open.filter { it.status == "yes" }
        Filter.IT -> open.filter { it.isIt && it.status != "no" }
        Filter.CHECK -> open.filter { it.status == "check" }
        Filter.CLOSING -> open.filter { it.status != "no" && (it.daysLeft() ?: 99L) <= 7 }
        Filter.CONTRACT -> open.filter { it.contract && it.status != "no" }
        Filter.REJECTED -> open.filter { it.status == "no" }
    }
    // Searching looks everywhere, so a job is never "lost" behind a tab.
    val found = if (query.isBlank()) base else open.filter { job ->
        job.title.contains(query.trim(), true) || job.org.contains(query.trim(), true) ||
            job.roles.any { it.name.contains(query.trim(), true) }
    }
    return found.sortedWith(if (f == Filter.CLOSING) compareBy { it.daysLeft() ?: 9999L } else byPriority)
}

@Composable
fun Heading(light: String, bold: String, second: String, modifier: Modifier = Modifier) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Faint, fontWeight = FontWeight.W400)) { append(light) }
            append(" $bold\n$second")
        },
        modifier = modifier, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.W600,
    )
}

@Composable
fun HomeScreen(vm: AppViewModel, list: LazyListState, onOpen: (Job, String) -> Unit) {
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Filter.FOR_YOU) }
    var searching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val jobs = vm.jobs
    val marks = vm.marks
    val shown = remember(jobs, marks, filter, query) { jobs.filtered(filter, query, marks) }
    val featured = remember(jobs, marks) {
        jobs.filtered(Filter.FOR_YOU, "", marks).filter { marks[it.id] != Mark.APPLIED }
            .sortedBy { it.daysLeft() ?: 9999L }.take(8)
    }

    val counts = remember(jobs, marks) { Filter.entries.associateWith { jobs.filtered(it, "", marks).size } }

    LazyColumn(
        state = list, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "top") { TopBar(vm) }
        item(key = "heading") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Heading("What", "Will", "You Apply Next?", Modifier.weight(1f))
                CircleButton(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, "Search", selected = true, size = 60.dp) {
                    searching = !searching
                    if (!searching) query = ""
                }
            }
        }
        item(key = "blocked") { BlockedNote(vm) }
        item(key = "search") {
            AnimatedVisibility(searching) {
                TextField(
                    query, { query = it }, singleLine = true, placeholder = { Text("Search all open jobs") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                )
            }
        }
        item(key = "filters") {
            Box(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                LiquidRow {
                    Filter.entries.forEach { f ->
                        val on = f == filter
                        val bg by animateColorAsState(if (on) Ink else Color.Transparent, label = "tab")
                        Box(
                            Modifier.height(52.dp).press { filter = f }.padding(3.dp).clip(CircleShape).background(bg)
                                .padding(horizontal = 22.dp),
                            Alignment.Center,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (f == Filter.IT) LocalField.current else f.label, color = if (on) Color.White else Dim, fontSize = 15.sp)
                                AnimatedContent(counts[f], transitionSpec = {
                                    (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                                }, label = "count") { n ->
                                    Text("$n", color = if (on) Color.White.copy(alpha = .6f) else Faint, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (filter == Filter.FOR_YOU && query.isBlank() && featured.isNotEmpty()) {
            item(key = "featured-title") { SectionTitle("Closing first", "${featured.size}") }
            item(key = "featured") {
                val row = rememberLazyListState()
                LazyRow(
                    state = row, flingBehavior = rememberSnapFlingBehavior(row),
                    contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) { items(featured, key = { it.id }) { job ->
                        // Cards grow as they reach the front of the row.
                        val scale = Modifier.graphicsLayer {
                            val info = row.layoutInfo
                            val item = info.visibleItemsInfo.find { it.key == job.id } ?: return@graphicsLayer
                            val away = (kotlin.math.abs(item.offset) / item.size.toFloat()).coerceIn(0f, 1f)
                            val s = 1f - .08f * away
                            scaleX = s; scaleY = s
                        }
                        BigCard(job, scale) { onOpen(job, "card-${job.id}") }
                    } }
            }
        }
        item(key = "list-title") {
            SectionTitle(if (query.isNotBlank()) "Search results" else if (filter == Filter.FOR_YOU) "All your matches" else if (filter == Filter.IT) LocalField.current else filter.label,
                "${shown.size}")
        }
        when {
            vm.loading -> item(key = "loading") { Skeleton(Modifier.padding(horizontal = 20.dp)) }
            shown.isEmpty() -> item(key = "empty") {
                Center { Text(if (vm.refreshing && vm.jobs.isEmpty()) "Getting the job list for the first time.\nThis takes a few minutes."
                    else "Nothing here right now.\nNew jobs are checked about every 30 minutes.", color = Dim,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            else -> items(shown, key = { "job-${it.id}" }) { job ->
                JobRow(job, vm.marks[job.id], Modifier.animateItem().padding(horizontal = 20.dp), "home-${job.id}") { onOpen(job, "home-${job.id}") }
            }
        }
    }
}

/** Shown only when the phone keeps stopping the background check, with the switch that allows it. */
@Composable
private fun BlockedNote(vm: AppViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var resumed by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val blocked = remember(resumed) {
        val free = context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        val checked = vm.store.lastCheck
        // No check runs at night, so the morning is not counted as late.
        !free && checked != 0L && LocalTime.now().hour >= 10 && System.currentTimeMillis() - checked > 3 * 60 * 60 * 1000L
    }
    if (blocked) Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(Color.White).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Your phone is stopping job alerts", fontSize = 16.sp, fontWeight = FontWeight.W600)
        Text("It pauses this app to save battery, so new jobs can reach you late.", color = Dim, fontSize = 13.sp)
        androidx.compose.material3.Button({
            val own = android.net.Uri.parse("package:" + context.packageName)
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own)) }
                .onFailure { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)) }
        }) { Text("Allow background checks") }
    }
}

@Composable
private fun TopBar(vm: AppViewModel) {
    val name = vm.profile.optString("name").substringBefore(' ')
    val hello = when (LocalTime.now().hour) { in 4..11 -> "Good morning!"; in 12..16 -> "Good afternoon!"; else -> "Good evening!" }
    val spin = if (vm.refreshing) {
        val angle by androidx.compose.animation.core.rememberInfiniteTransition(label = "spin").animateFloat(
            0f, 360f, androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "a")
        angle
    } else 0f
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        LiquidRow {
            Box(Modifier.size(56.dp).padding(4.dp).clip(CircleShape).background(Ink), Alignment.Center) {
                Text(name.take(1), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.W600)
            }
            Column(Modifier.height(56.dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Text(hello, color = Dim, fontSize = 12.sp, lineHeight = 16.sp)
                Text(name, fontWeight = FontWeight.W600, fontSize = 15.sp, lineHeight = 20.sp)
            }
        }
        CircleButton(Icons.Outlined.Refresh, "Check for new jobs", Modifier.rotate(spin), background = Color.White) { vm.refresh() }
    }
}

@Composable
fun SectionTitle(title: String, side: String = "") {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.W500)
        Text(side, color = Dim, fontSize = 14.sp)
    }
}

@Composable
private fun Center(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { content() }

@Composable
private fun Fact(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.height(52.dp).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), Alignment.Center) {
            Icon(icon, null, tint = Ink, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.padding(start = 8.dp, end = 10.dp)) {
            Text(label, color = Color.White.copy(alpha = .75f), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
            Text(value, color = Color.White, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 76.dp))
        }
    }
}

private fun String.short(fallback: String) = Regex("₹\\s?[\\d,.]+( ?[Ll]akhs?)?|\\d[\\d,]*\\+?").find(this)?.value ?: fallback

@Composable
private fun BigCard(job: Job, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.width(290.dp).height(380.dp).press(onClick)) {
        Photo(job.photo, Modifier.fillMaxSize().travels("card-${job.id}").clip(Notched(66.dp)))
        Box(Modifier.align(Alignment.TopEnd).size(58.dp).clip(CircleShape).background(Ink), Alignment.Center) {
            Icon(Icons.Outlined.ArrowOutward, "Open", tint = Color.White)
        }
        Column(Modifier.padding(20.dp).padding(end = 56.dp)) {
            Text(job.name, color = Color.White,
                fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.W600, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val glass = Color.White.copy(alpha = .2f)
            LiquidRow(color = glass, gap = 0.dp) {
                Fact(Icons.Outlined.Timer, "Time", job.leftText())
                Fact(Icons.Outlined.Groups, "Posts", job.vacancies.short("—"))
            }
            LiquidRow(color = glass, gap = 0.dp) {
                Fact(Icons.Outlined.CurrencyRupee, "Fee", job.fee.short("See notice"))
                Fact(Icons.Outlined.WorkOutline, "Field", if (job.isIt) LocalField.current else "General")
            }
        }
    }
}

@Composable
fun Chip(text: String, color: Color = Ink, background: Color = Bg) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.W500, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobRow(job: Job, mark: Mark?, modifier: Modifier = Modifier, key: String, onClick: () -> Unit) {
    val days = job.daysLeft()
    Row(
        modifier.fillMaxWidth().press(onClick).clip(RoundedCornerShape(28.dp)).background(Color.White).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Photo(job.photo, Modifier.size(84.dp).travels(key).clip(RoundedCornerShape(20.dp)), shade = false, small = true)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(job.name, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.W600, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text(job.org.ifEmpty { job.myRoles.firstOrNull()?.name ?: "" }, color = Dim, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            // Wraps to a second line when there are too many to fit, instead of squeezing the last one.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(job.leftText(), if (days != null && days <= 3) Color.White else Ink, if (days != null && days <= 3) Coral else Bg)
                if (job.contract) Chip("Contract", Amber)
                if (job.isIt) Chip(LocalField.current, Color.White, Ink)
                else if (mark == null && job.status == "yes") job.posts?.let { Chip(if (it == 1) "1 post" else "$it posts") }
                when {
                    mark == Mark.APPLIED -> Chip("Applied", Color.White, Teal)
                    mark != null -> Chip(mark.label)
                    job.status == "check" -> Chip("Check once", Amber)
                    job.status == "no" -> Chip("Not eligible", Coral)
                }
            }
        }
    }
}
