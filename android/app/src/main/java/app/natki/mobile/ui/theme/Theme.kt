package app.natki.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object NatkiColors {
    val Canvas = Color(0xFF0A0A0C)
    val Surface = Color(0xFF131317)
    val Glass = Color(0xCC1B1B21)
    val GlassElevated = Color(0xE622222A)
    val Border = Color(0x1FFFFFFF)
    val BorderStrong = Color(0x33FFFFFF)
    val Primary = Color(0xFFFFFFFF)
    val OnPrimary = Color(0xFF0A0A0C)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
    val ErrorSurface = Color(0xFF23181A)
    val ErrorText = Color(0xFFFCA5A5)
}

private val NatkiDarkColorScheme = darkColorScheme(
    primary = NatkiColors.Primary,
    onPrimary = NatkiColors.OnPrimary,
    background = NatkiColors.Canvas,
    onBackground = NatkiColors.TextPrimary,
    surface = NatkiColors.Surface,
    onSurface = NatkiColors.TextPrimary,
    surfaceVariant = NatkiColors.Glass,
    onSurfaceVariant = NatkiColors.TextSecondary,
    outline = NatkiColors.Border,
    error = NatkiColors.ErrorText,
    onError = NatkiColors.OnPrimary,
)

@Composable
fun NatkiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NatkiDarkColorScheme,
        content = content,
    )
}
