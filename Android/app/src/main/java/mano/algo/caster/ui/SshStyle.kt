package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Shared aesthetic for Tools & Settings that preserves the dark-slate SSH look in dark theme
 * (including AMOLED true black) and adapts cleanly to light surfaces in light theme.
 */
internal object SshStyle {
    private val isLight: Boolean
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val Bg: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.background else {
            if (MaterialTheme.colorScheme.background == Color.Black) Color.Black else Color(0xFF0B0E14)
        }

    val CardBg: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.surfaceContainerLow else Color(0xFF131926)

    val CardBorder: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.outlineVariant else Color(0xFF232C3F)

    val ChipBg: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.surfaceContainer else Color(0xFF1B2232)

    val Accent: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFF0284C7) else Color(0xFF38BDF8)

    val OnAccent: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color.White else Color(0xFF07111A)

    val Violet: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFF7C3AED) else Color(0xFFA78BFA)

    val Green: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFF16A34A) else Color(0xFF22C55E)

    val Amber: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFFD97706) else Color(0xFFF59E0B)

    val Pink: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFFDB2777) else Color(0xFFF472B6)

    val Teal: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) Color(0xFF0D9488) else Color(0xFF2DD4BF)

    val TextPrimary: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.onSurface else Color(0xFFE2E8F0)

    val TextMuted: Color
        @Composable
        @ReadOnlyComposable
        get() = if (isLight) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF94A3B8)

    @Composable
    fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedBorderColor = Accent,
        unfocusedBorderColor = CardBorder,
        focusedLabelColor = Accent,
        unfocusedLabelColor = TextMuted,
        cursorColor = Accent,
        focusedContainerColor = ChipBg,
        unfocusedContainerColor = ChipBg,
    )
}

@Composable
internal fun SshStyledCard(
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SshStyle.CardBg,
        border = BorderStroke(1.dp, SshStyle.CardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = SshStyle.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SshStyle.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            content()
        }
    }
}
