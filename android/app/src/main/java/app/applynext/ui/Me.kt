package app.applynext.ui

import kotlinx.coroutines.launch
import app.applynext.Board
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.applynext.Alerts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.AppViewModel
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.W600)
        content()
    }
}

@Composable
fun MeScreen(vm: AppViewModel) {
    val p = vm.profile
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading("About", "You", "Jobs match this", Modifier.statusBarsPadding().padding(20.dp))
        Card(p.optString("name").ifEmpty { "Your details" }) { ProfileForm(vm) }
        Card("Job updates") {
            val last = if (vm.lastRefresh == 0L) "Using the jobs packed with the app" else "Last checked " +
                Instant.ofEpochMilli(vm.lastRefresh).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH))
            Text(last, color = Dim, fontSize = 13.sp)
            Text("Looks for new jobs about every 30 minutes and alerts you. Also reminds you of last dates once a day.",
                color = Dim, fontSize = 13.sp)
            Button({ vm.refresh() }, enabled = !vm.refreshing) { Text(if (vm.refreshing) "Checking…" else "Check now") }
        }
        AlertsCard(vm)
        PicturesCard()
        Card("Good to know") {
            Text("Jobs come from indgovtjobs.in and freejobalert.com. The app reads blog posts, not official rules, so it can be wrong. " +
                "Confirm every job in the official notification.", color = Dim, fontSize = 13.sp)
            var credits by remember { mutableStateOf<String?>(null) }
            TextButton({
                credits = if (credits == null) context.assets.open("credits.txt").bufferedReader().use { it.readText() } else null
            }) { Text("Photo credits", color = Ink) }
            credits?.let { Text(it, color = Dim, fontSize = 11.sp) }
        }
    }
}

/** Job pictures from the user's own Pinterest board. */
@Composable
private fun PicturesCard() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf(Board.link) }
    var said by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Card("Your pictures") {
        Text("Save pictures you like to a public Pinterest board and paste its link here. Each job gets one. " +
            "New pins show up within a day.", color = Dim, fontSize = 13.sp)
        OutlinedTextField(typed, { typed = it }, label = { Text("Board link") }, singleLine = true,
            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
        Button({
            busy = true
            scope.launch { said = Board.use(context, typed); busy = false }
        }, enabled = !busy && typed.isNotBlank()) { Text(if (busy) "Reading the board…" else "Use this board") }
        if (said.isNotEmpty()) Text(said, color = Dim, fontSize = 13.sp)
        else if (Board.pictures.isNotEmpty()) Text("Using ${Board.pictures.size} pictures from your board.", color = Teal, fontSize = 13.sp)
        if (Board.link.isNotEmpty()) TextButton({ Board.remove(context); typed = ""; said = "" }) {
            Text("Go back to the built-in photos", color = Ink)
        }
    }
}

/** Phones often stop background checks to save battery. These switches prevent that. */
@Composable
private fun AlertsCard(vm: AppViewModel) {
    val context = LocalContext.current
    var resumed by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val free = remember(resumed) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    val checked = remember(resumed) { vm.store.lastCheck }
    Card("Alerts") {
        Text(if (checked == 0L) "The background check has not run yet." else "Background check last ran " +
            Instant.ofEpochMilli(checked).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)), color = Dim, fontSize = 13.sp)
        val own = Uri.parse("package:" + context.packageName)
        val settings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)
        fun open(intent: Intent) = runCatching { context.startActivity(intent) }.onFailure { context.startActivity(settings) }
        if (free) Text("Battery limit is off. Good.", color = Teal, fontSize = 13.sp)
        else Button({ open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own)) }) { Text("Stop battery limit") }
        if (Build.MANUFACTURER.equals("Xiaomi", true)) {
            Text("Xiaomi also needs Autostart turned on for this app.", color = Dim, fontSize = 13.sp)
            Button({ open(Intent().setClassName("com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity")) }) { Text("Turn on Autostart") }
        }
        TextButton({ Alerts.show(context, 3, Alerts.NEW, "Test alert", "This is how a new job will reach you.") }) {
            Text("Send a test alert", color = Ink)
        }
    }
}
