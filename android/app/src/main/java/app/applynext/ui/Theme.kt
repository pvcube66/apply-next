package app.applynext.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.applynext.R

val Bg = Color(0xFFE8EDEC)
val Ink = Color(0xFF0B0D0E)
val Dim = Color(0xFF6F787B)
val Faint = Color(0xFFA5ADB0)
val Teal = Color(0xFF1B9E92)
val Coral = Color(0xFFD6452C)
val Amber = Color(0xFF9A6700)
val Pink = Color(0xFFE5487E)

// One file per weight: some phones (seen on Xiaomi) ignore the weight setting of a variable font.
val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.W400), Font(R.font.onest_medium, FontWeight.W500),
    Font(R.font.onest_semibold, FontWeight.W600), Font(R.font.onest_bold, FontWeight.W700),
)

private fun Typography.withFont(): Typography {
    fun TextStyle.f() = copy(fontFamily = Onest)
    return copy(
        displaySmall = displaySmall.f(), headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(),
        headlineSmall = headlineSmall.f(), titleLarge = titleLarge.f(), titleMedium = titleMedium.f(),
        titleSmall = titleSmall.f(), bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Ink, onPrimary = Color.White, background = Bg, onBackground = Ink, surface = Color.White,
        onSurface = Ink, surfaceVariant = Color.White, onSurfaceVariant = Dim, secondaryContainer = Ink,
        onSecondaryContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainer = Color.White,
        surfaceContainerLow = Color.White, outline = Faint,
    ),
    typography = Typography().withFont(),
    content = content,
)
