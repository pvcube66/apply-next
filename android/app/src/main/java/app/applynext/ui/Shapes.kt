package app.applynext.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A tap target that shrinks a little while pressed. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

/** A row whose children are joined by soft necks, the signature shape of the design. */
@Composable
fun LiquidRow(modifier: Modifier = Modifier, color: Color = Color.White, gap: Dp = (-2).dp, content: @Composable () -> Unit) {
    val rects = remember { mutableStateOf(emptyList<Rect>()) }
    val neck = remember { Path() }
    Layout(
        content = content,
        modifier = modifier.drawBehind {
            val list = rects.value
            val solid = color.copy(alpha = 1f)
            val canvas = drawContext.canvas
            if (color.alpha < 1f) canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = color.alpha })
            list.forEach {
                val r = minOf(it.height / 2, 28.dp.toPx())
                drawRoundRect(solid, it.topLeft, it.size, CornerRadius(r, r))
            }
            list.zipWithNext { a, b ->
                val h = minOf(a.height, b.height)
                val x1 = a.right - minOf(a.height / 2, 28.dp.toPx())
                val x2 = b.left + minOf(b.height / 2, 28.dp.toPx())
                val mid = (x1 + x2) / 2
                val d = x2 - x1
                val dip = h * 0.17f
                neck.reset()
                neck.moveTo(x1, 0f)
                neck.cubicTo(x1 + d * .3f, 0f, mid - d * .15f, dip, mid, dip)
                neck.cubicTo(mid + d * .15f, dip, x2 - d * .3f, 0f, x2, 0f)
                neck.lineTo(x2, h)
                neck.cubicTo(x2 - d * .3f, h, mid + d * .15f, h - dip, mid, h - dip)
                neck.cubicTo(mid - d * .15f, h - dip, x1 + d * .3f, h, x1, h)
                neck.close()
                drawPath(neck, solid)
            }
            if (color.alpha < 1f) canvas.restore()
        },
    ) { measurables, constraints ->
        val g = gap.roundToPx()
        val items = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = items.sumOf { it.width } + g * (items.size - 1).coerceAtLeast(0)
        val height = items.maxOfOrNull { it.height } ?: 0
        layout(width.coerceAtLeast(0), height) {
            var x = 0
            val out = ArrayList<Rect>(items.size)
            items.forEach {
                it.place(x, 0)
                out.add(Rect(Offset(x.toFloat(), 0f), Size(it.width.toFloat(), it.height.toFloat())))
                x += it.width + g
            }
            if (rects.value != out) rects.value = out
        }
    }
}

/** A round icon button; black when selected. */
@Composable
fun CircleButton(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, selected: Boolean = false,
    size: Dp = 52.dp, background: Color = Color.Transparent, tint: Color = Ink, onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (selected) Ink else background, label = "bg")
    Box(modifier.size(size).press(onClick).clip(CircleShape).background(bg), Alignment.Center) {
        Icon(icon, label, tint = if (selected) Color.White else tint, modifier = Modifier.size(size * .42f))
    }
}

/** A rounded card with a bite taken out of the top-right corner for a button. */
class Notched(private val notch: Dp, private val corner: Dp = 32.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val n = with(density) { notch.toPx() }
        val r = with(density) { corner.toPx() }
        val k = n * .36f
        val w = size.width
        val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(r, 0f)
            lineTo(w - n - k, 0f)
            quadraticTo(w - n, 0f, w - n, k)
            lineTo(w - n, n - k)
            quadraticTo(w - n, n, w - n + k, n)
            lineTo(w - k, n)
            quadraticTo(w, n, w, n + k)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            close()
        })
    }
}
