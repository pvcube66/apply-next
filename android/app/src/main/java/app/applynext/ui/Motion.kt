@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.applynext.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** What a photo needs to travel between the list and the job page. */
class Shared(val scope: SharedTransitionScope, val screen: AnimatedVisibilityScope, val opened: String?)

val LocalShared = compositionLocalOf<Shared?> { null }

/**
 * The photo tagged [key] grows from where it was tapped into the job page, and shrinks back.
 * Only the opened one moves, so put it before any clip.
 */
@Composable
fun Modifier.travels(key: String): Modifier {
    val shared = LocalShared.current ?: return this
    return with(shared.scope) {
        // The photo itself moves; nothing is cross-faded.
        this@travels.sharedElement(rememberSharedContentState(key), shared.screen)
    }
}

/** Keeps a button or title on top of a photo that is still moving. */
@Composable
fun Modifier.aboveTravel(): Modifier {
    val shared = LocalShared.current ?: return this
    return with(shared.scope) { this@aboveTravel.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f) }
}

/** Grey cards with a passing shine, shown while the first list is being read. */
@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val shine by rememberInfiniteTransition(label = "shine")
        .animateFloat(-1f, 2f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "shine-at")
    fun Modifier.glow() = drawBehind {
        val x = shine * size.width
        drawRect(Brush.linearGradient(listOf(Color(0xFFE9E7E4), Color(0xFFF7F5F2), Color(0xFFE9E7E4)),
            Offset(x - size.width / 2, 0f), Offset(x + size.width / 2, size.height)))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White).padding(10.dp)) {
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)).glow())
                Column(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(.9f, .6f, .35f).forEach { w -> Box(Modifier.fillMaxWidth(w).height(14.dp).clip(RoundedCornerShape(7.dp)).glow()) }
                }
            }
        }
    }
}
