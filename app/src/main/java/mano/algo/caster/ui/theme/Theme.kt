package mano.algo.caster.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val DarkColorScheme = darkColorScheme(
    primary = Indigo80,
    onPrimary = Indigo10,
    primaryContainer = IndigoDeep,
    onPrimaryContainer = Indigo90,
    secondary = Sky80,
    onSecondary = Color(0xFF042230),
    secondaryContainer = Color(0xFF123042),
    onSecondaryContainer = Color(0xFFC5EEFF),
    tertiary = Amber80,
    background = InkDark,
    surface = InkDark,
    onSurface = Color(0xFFF1F3F9),
    onSurfaceVariant = Color(0xFF9EA6BC),
    outline = Color(0xFF5D667D),
    outlineVariant = Color(0xFF2A344B),
    surfaceContainerLowest = DarkContainerLowest,
    surfaceContainerLow = DarkContainerLow,
    surfaceContainer = DarkContainer,
    surfaceContainerHigh = DarkContainerHigh,
    surfaceContainerHighest = DarkContainerHighest,
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo40,
    onPrimary = Color.White,
    primaryContainer = Indigo90,
    onPrimaryContainer = Indigo10,
    secondary = Sky40,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F3FA),
    onSecondaryContainer = Color(0xFF083240),
    tertiary = Amber40,
    background = InkLight,
    surface = InkLight,
    onSurface = Color(0xFF10131C),
    onSurfaceVariant = Color(0xFF4F566B),
    outline = Color(0xFF868EA6),
    outlineVariant = Color(0xFFD6DCEB),
    surfaceContainerLowest = LightContainerLowest,
    surfaceContainerLow = LightContainerLow,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = LightContainerHighest,
)

private val AuroraDarkScheme = DarkColorScheme.copy(
    background = AuroraDarkBackground,
    surface = AuroraDarkBackground,
    onSurface = Color(0xFFF3F4FB),
    onSurfaceVariant = Color(0xFFA5ABC7),
    outline = Color(0xFF626A8A),
    outlineVariant = Color(0xFF2D3252),
    surfaceContainerLowest = AuroraDarkLowest,
    surfaceContainerLow = AuroraDarkLow,
    surfaceContainer = AuroraDark,
    surfaceContainerHigh = AuroraDarkHigh,
    surfaceContainerHighest = AuroraDarkHighest,
)

private val AuroraLightScheme = LightColorScheme.copy(
    background = AuroraLightBackground,
    surface = AuroraLightBackground,
    onSurface = Color(0xFF0F1220),
    onSurfaceVariant = Color(0xFF50577A),
    outline = Color(0xFF8189AB),
    outlineVariant = Color(0xFFD9DDF0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AuroraLightLow,
    surfaceContainer = AuroraLight,
    surfaceContainerHigh = AuroraLightHigh,
    surfaceContainerHighest = AuroraLightHighest,
)

private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** True inside the TV/PC remote, which keeps its original look while the rest of the app uses the Aurora style. */
val LocalLegacyStyle = androidx.compose.runtime.staticCompositionLocalOf { false }

// One set of corner sizes for the whole app, so every card, button and field rounds the same way.
private val CasterShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CasterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Off by default so the app matches the web page's brand colours; set true for Material You colours (Android 12+).
    dynamicColor: Boolean = false,
    /** The original palette, shapes and type, used for the remote screens. */
    legacy: Boolean = false,
    content: @Composable () -> Unit
) {
    val themeConfig by ThemePrefs.state.collectAsStateWithLifecycle()
    val accent = themeConfig.accent
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> (if (legacy) DarkColorScheme else AuroraDarkScheme).copy(
            primary = accent.darkPrimary,
            primaryContainer = accent.darkContainer,
            background = if (themeConfig.amoledBlack) Color.Black else if (legacy) InkDark else AuroraDarkBackground,
            surface = if (themeConfig.amoledBlack) Color.Black else if (legacy) InkDark else AuroraDarkBackground,
            surfaceContainerLowest = if (themeConfig.amoledBlack) Color.Black else if (legacy) DarkContainerLowest else AuroraDarkLowest,
            surfaceContainerLow = if (themeConfig.amoledBlack) Color(0xFF0A0A0C) else if (legacy) DarkContainerLow else AuroraDarkLow,
        )
        else -> (if (legacy) LightColorScheme else AuroraLightScheme).copy(
            primary = accent.lightPrimary,
            primaryContainer = accent.lightContainer,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalLegacyStyle provides legacy) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (legacy) Typography else AuroraTypography,
            shapes = if (legacy) CasterShapes else AuroraShapes,
            content = content
        )
    }
}
