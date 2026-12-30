package app.quizgram.mentor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RoyalBlue = Color(0xFF2563EB)
val SkyTeal = Color(0xFF0EA5E9)
val DeepNavy = Color(0xFF0F172A)
val Emerald = Color(0xFF10B981)
val AmberAccent = Color(0xFFD97706)
val VioletAccent = Color(0xFF7C3AED)
val RoseDanger = Color(0xFFDC2626)

private val LightColors = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0ECFF),
    onPrimaryContainer = Color(0xFF102A63),
    secondary = Emerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF7EE),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = VioletAccent,
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF5B6B82),
    outline = Color(0xFFDCE3EE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF081B3E),
    primaryContainer = Color(0xFF172C54),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E1E),
    secondaryContainer = Color(0xFF0E3A2D),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFFA78BFA),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF131D31),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C2942),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF283856)
)

@Composable
fun StudyMentorTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
