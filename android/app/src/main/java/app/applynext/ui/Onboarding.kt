package app.applynext.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.KeyboardDoubleArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun Onboarding(name: String, onDone: () -> Unit) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(900)) }
    LightStatusIcons()
    Box(Modifier.fillMaxSize()) {
        Photo("hero", Modifier.fillMaxSize(), pick = "welcome")
        DriftingPetals()
        Column(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(28.dp)
                .graphicsLayer { alpha = rise.value; translationY = (1 - rise.value) * 120 },
        ) {
            Text(if (name.isEmpty()) "Hi," else "Hi $name,", color = Color.White.copy(alpha = .85f), fontSize = 20.sp)
            Spacer(Modifier.height(8.dp))
            Text("Only the jobs\nyou can actually\napply for", color = Color.White, fontSize = 38.sp,
                lineHeight = 44.sp, fontWeight = FontWeight.W600)
            Spacer(Modifier.height(28.dp))
            SwipeButton(onDone)
        }
    }
}

@Composable
private fun SwipeButton(onDone: () -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    // Updated directly while dragging, so the release check never reads a stale position.
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val max = (width - with(density) { 76.dp.toPx() }).coerceAtLeast(1f)

    Box(
        Modifier.fillMaxWidth().height(76.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f))
            .onSizeChanged { width = it.width }
            .semantics { onClick("Explore jobs") { onDone(); true } },
    ) {
        Text("Swipe to explore", color = Color.White, fontSize = 17.sp,
            modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = 1 - (offset / max) })
        Icon(Icons.Outlined.KeyboardDoubleArrowRight, null, tint = Color.White,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 26.dp))
        Box(
            Modifier.offset { IntOffset(offset.roundToInt(), 0) }.padding(6.dp).size(64.dp).clip(CircleShape)
                .background(Color.White)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta -> offset = (offset + delta).coerceIn(0f, max) },
                    onDragStopped = { velocity ->
                        // A quick flick counts too.
                        val pass = offset > max * .6f || (velocity > 1500f && offset > max * .25f)
                        if (pass) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        animate(offset, if (pass) max else 0f, animationSpec = tween(if (pass) 160 else 250)) { v, _ -> offset = v }
                        if (pass) onDone()
                    },
                ),
            Alignment.Center,
        ) { Icon(Icons.Outlined.Explore, "Swipe to explore", tint = Ink) }
    }
}
