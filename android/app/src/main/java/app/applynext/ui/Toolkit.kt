package app.applynext.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.applynext.AppViewModel
import app.applynext.Resizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val documents = listOf(
    "10th certificate (proof of date of birth)", "12th certificate and marks memo",
    "Highest qualification certificate", "All marks memos", "CGPA to percentage proof (if you have CGPA)",
    "Category certificate, if you have one", "Aadhaar card", "PAN card", "Residence / nativity certificate",
    "Passport photos (white background)", "Signature in black ink", "Left thumb impression (bank exams)",
    "Active email and phone number",
)

private class Preset(val label: String, val w: Int, val h: Int, val min: Int, val max: Int, val crop: Boolean)

private val presets = listOf(
    Preset("Photo (bank)", 200, 230, 20, 50, true),
    Preset("Signature (bank)", 140, 60, 10, 20, false),
    Preset("Thumb (bank)", 240, 240, 20, 50, false),
    Preset("Photo (SSC style)", 350, 450, 20, 50, true),
    Preset("Custom", 300, 300, 10, 100, false),
)

@Composable
fun ToolkitScreen(vm: AppViewModel) {
    var ticked by remember { mutableStateOf(vm.store.ticked()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading("Get", "Ready", "Before you apply", Modifier.statusBarsPadding().padding(20.dp))
        ResizeCard()
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White)
            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Documents", fontSize = 17.sp, fontWeight = FontWeight.W600)
            Text("${ticked.count { it in documents }} of ${documents.size} ready", color = Dim, fontSize = 13.sp)
            LinearProgressIndicator(
                progress = { ticked.count { it in documents }.toFloat() / documents.size },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = Teal, trackColor = Bg,
                drawStopIndicator = {},
            )
            documents.forEach { name ->
                val on = name in ticked
                Row(Modifier.fillMaxWidth().press {
                    ticked = if (on) ticked - name else ticked + name
                    vm.store.setTicked(ticked)
                }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Ink else Color.White)
                        .border(1.5.dp, if (on) Ink else Faint, CircleShape), Alignment.Center) {
                        if (on) Icon(Icons.Outlined.Check, "Ready", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Text(name, fontSize = 14.sp, color = if (on) Dim else Ink, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun ResizeCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by rememberSaveable { mutableIntStateOf(0) }
    var width by rememberSaveable { mutableStateOf("${presets[0].w}") }
    var height by rememberSaveable { mutableStateOf("${presets[0].h}") }
    var minKb by rememberSaveable { mutableStateOf("${presets[0].min}") }
    var maxKb by rememberSaveable { mutableStateOf("${presets[0].max}") }
    var crop by rememberSaveable { mutableStateOf(presets[0].crop) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Resizer.Result?>(null) }
    var status by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) source = uri.toString()
    }

    // Redo the picture whenever the source or any setting changes.
    LaunchedEffect(source, width, height, minKb, maxKb, crop) {
        val uri = source ?: return@LaunchedEffect
        result = null
        val w = width.toIntOrNull() ?: 0
        val h = height.toIntOrNull() ?: 0
        val min = minKb.toIntOrNull() ?: 0
        val max = maxKb.toIntOrNull() ?: 0
        if (w !in 20..2000 || h !in 20..2000 || max !in 2..2000 || min !in 0..max) {
            status = "Check the size and KB values"
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(300)
        withContext(Dispatchers.Default) {
            runCatching { Resizer.resize(context, Uri.parse(uri), w, h, min, max, crop) }
        }.onSuccess {
            result = it
            status = "%d × %d px, %.1f KB".format(w, h, it.kb) +
                if (it.kb > max || it.kb < min) " (could not reach the limits)" else ""
        }.onFailure { status = "Could not read that picture. Pick it again." }
    }

    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Photo and signature resizer", fontSize = 17.sp, fontWeight = FontWeight.W600)
        Text("Common sizes. Each notice can differ, so check it.", color = Dim, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            presets.forEachIndexed { i, p ->
                Box(Modifier.press {
                    choice = i; width = "${p.w}"; height = "${p.h}"; minKb = "${p.min}"; maxKb = "${p.max}"; crop = p.crop
                }.clip(CircleShape).background(if (choice == i) Ink else Bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(p.label, color = if (choice == i) Color.White else Ink, fontSize = 13.sp)
                }
            }
        }
        @Composable
        fun field(label: String, value: String, set: (String) -> Unit, modifier: Modifier) = OutlinedTextField(
            value, { v -> set(v.filter(Char::isDigit).take(4)) }, modifier, label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field("Width", width, { width = it }, Modifier.weight(1f))
            field("Height", height, { height = it }, Modifier.weight(1f))
            field("Min KB", minKb, { minKb = it }, Modifier.weight(1f))
            field("Max KB", maxKb, { maxKb = it }, Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Crop to fill the frame", Modifier.weight(1f), fontSize = 14.sp)
            Switch(crop, { crop = it })
        }
        result?.let {
            Image(it.preview.asImageBitmap(), "Preview", Modifier.align(Alignment.CenterHorizontally)
                .heightIn(max = 220.dp).border(1.dp, Faint))
        }
        if (source != null && status.isNotEmpty()) Text(status, color = Dim, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.weight(1f).height(48.dp)) { Text(if (source == null) "Pick picture" else "Change", color = Ink) }
            Button({
                val done = result ?: return@Button
                scope.launch {
                    status = withContext(Dispatchers.IO) {
                        runCatching { "Saved to " + Resizer.save(context, done.bytes, presets[choice].label.substringBefore(' ').lowercase()) }
                            .getOrElse { "Could not save the picture" }
                    }
                }
            }, Modifier.weight(1f).height(48.dp), enabled = result != null) { Text("Save") }
        }
    }
}
