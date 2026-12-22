package app.applynext

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import app.applynext.ui.LocalShared
import app.applynext.ui.Shared
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.applynext.core.Person
import app.applynext.core.variants
import app.applynext.ui.*

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** Job named by the alert that was tapped. */
    private var asked by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked = intent.getStringExtra(Alerts.JOB)
        vm.reload() // the background check may have found it after this screen was loaded
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        RefreshWorker.schedule(this)
        if (savedInstanceState == null) asked = intent.getStringExtra(Alerts.JOB)
        setContent {
            AppTheme {
                CompositionLocalProvider(LocalField provides if (variants(vm.profile).any { Person(it).csit }) "IT" else "Your field") {
                    App(vm, asked) { asked = null }
                }
            }
        }
    }
}

@Composable
private fun App(vm: AppViewModel, asked: String?, onAsked: () -> Unit) {
    val context = LocalContext.current
    var onboarded by rememberSaveable { mutableStateOf(vm.store.onboarded) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { Photos.preload(context.applicationContext) }
    LaunchedEffect(vm.message) {
        vm.message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); vm.message = null }
    }

    // Someone who has not said who they are yet is asked after the welcome screen.
    var described by rememberSaveable { mutableStateOf(vm.store.described) }
    AnimatedContent(
        targetState = if (!onboarded) 0 else if (!described) 1 else 2,
        transitionSpec = {
            (slideInHorizontally(tween(420)) { it } + fadeIn(tween(420))) togetherWith
                (slideOutHorizontally(tween(420)) { -it / 3 } + fadeOut(tween(250)))
        },
        label = "stage",
    ) { stage ->
        when (stage) {
            0 -> Onboarding(vm.profile.optString("name").substringBefore(' ')) {
                vm.store.onboarded = true
                onboarded = true
                if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            1 -> Setup(vm) {
                described = true
                vm.refresh()
            }
            else -> Main(vm, asked, onAsked)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Main(vm: AppViewModel, asked: String?, onAsked: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    // Which photo was tapped, so that one grows into the job page and back.
    var openFrom by rememberSaveable { mutableStateOf("") }
    val homeList = rememberLazyListState()
    val keep = rememberSaveableStateHolder()

    // A tapped alert opens its job.
    LaunchedEffect(asked, vm.jobs) {
        asked?.let { id -> if (vm.job(id) != null) { openFrom = ""; openId = id; onAsked() } }
    }
    BackHandler(openId != null) { openId = null }
    BackHandler(openId == null && tab != 0) { tab = 0 }

    SharedTransitionLayout(Modifier.fillMaxSize().background(Bg)) {
        AnimatedContent(
            targetState = openId,
            transitionSpec = {
                if (targetState != null) (slideInVertically(tween(380)) { it / 8 } + fadeIn(tween(300))) togetherWith fadeOut(tween(250))
                else fadeIn(tween(300)) togetherWith (slideOutVertically(tween(320)) { it / 8 } + fadeOut(tween(250)))
            },
            label = "screen",
        ) { id ->
            CompositionLocalProvider(LocalShared provides Shared(this@SharedTransitionLayout, this, openFrom)) {
            val job = id?.let(vm::job)
            if (job != null) {
                keep.SaveableStateProvider("job-${job.id}") { DetailScreen(vm, job) { openId = null } }
            } else keep.SaveableStateProvider("tabs") {
                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val way = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(tween(320)) { way * it / 5 } + fadeIn(tween(260, delayMillis = 60))) togetherWith
                                (slideOutHorizontally(tween(320)) { -way * it / 5 } + fadeOut(tween(120)))
                        },
                        label = "tabs",
                    ) { shown ->
                        keep.SaveableStateProvider("tab-$shown") {
                            val open: (Job, String) -> Unit = { job, from -> openFrom = from; openId = job.id }
                            when (shown) {
                                0 -> HomeScreen(vm, homeList, open)
                                1 -> MyListScreen(vm, open)
                                2 -> ToolkitScreen(vm)
                                else -> MeScreen(vm)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(.75f to Bg, 1f to Bg.copy(alpha = 0f)))
                        .statusBarsPadding().height(8.dp))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp)
                        .background(Brush.verticalGradient(0f to Bg.copy(alpha = 0f), .7f to Bg)))
                    LiquidRow(
                        color = Color.White, gap = 2.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
                    ) {
                        listOf(Icons.Outlined.Home to "Jobs", Icons.Outlined.BookmarkBorder to "My list",
                            Icons.Outlined.TaskAlt to "Get ready", Icons.Outlined.PersonOutline to "About you",
                        ).forEachIndexed { i, (icon, label) ->
                            Box(Modifier.padding(0.dp)) { CircleButton(icon, label, selected = tab == i, size = 62.dp) { tab = i } }
                        }
                    }
                }
            }
            }
        }
    }
}
