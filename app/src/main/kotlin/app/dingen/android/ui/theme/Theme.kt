package app.dingen.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The colour tokens of DESIGN.md in the main repository (the token block of
 * apps/web/src/styles.css), light and dark. Screens take colours from here
 * or from the Material colour scheme built on them, never raw values.
 */
@Immutable
data class DingenColors(
    val bg: Color,
    val surface: Color,
    val sidebar: Color,
    val fg: Color,
    val muted: Color,
    val line: Color,
    val check: Color,
    val scrim: Color,
    val accent: Color,
    val accentFill: Color,
    val onAccent: Color,
    val tint: Color,
    val red: Color,
    val errorFill: Color,
    val ok: Color,
    val inbox: Color,
    val today: Color,
    val upcoming: Color,
    val someday: Color,
    val logbook: Color,
    val evening: Color,
    /** The colours a user can give an area, by colour id. */
    val area: Map<String, Color>,
)

private val LightAccent = Color(0xFF2F7DE1)
private val DarkAccent = Color(0xFF5B9BF5)

val LightDingenColors = DingenColors(
    bg = Color(0xFFF4F4F1),
    surface = Color(0xFFFFFFFF),
    sidebar = Color(0xFFEBEBE6),
    fg = Color(0xFF1C1C1E),
    muted = Color(0xFF7B7B80),
    line = Color(0xFFE2E2DD),
    check = Color(0xFFC9C9C4),
    scrim = Color(0x47000000),
    accent = LightAccent,
    accentFill = LightAccent,
    onAccent = Color(0xFFFFFFFF),
    tint = LightAccent.copy(alpha = 0.12f),
    red = Color(0xFFCC3B30),
    errorFill = Color(0xFFCC3B30),
    ok = Color(0xFF2F9E5B),
    inbox = Color(0xFF3A86D6),
    today = Color(0xFFE5B100),
    upcoming = Color(0xFFCC3B30),
    someday = Color(0xFFB08A5A),
    logbook = Color(0xFF3F9F6E),
    evening = Color(0xFF5B5BD6),
    area = mapOf(
        "red" to Color(0xFFE5484D),
        "orange" to Color(0xFFF0762B),
        "yellow" to Color(0xFFD9A400),
        "green" to Color(0xFF3FA34D),
        "mint" to Color(0xFF1FB5A0),
        "blue" to Color(0xFF2F7DE1),
        "indigo" to Color(0xFF5B5BD6),
        "purple" to Color(0xFF9A52D0),
        "pink" to Color(0xFFDC4F93),
    ),
)

val DarkDingenColors = DingenColors(
    bg = Color(0xFF1B1B1D),
    surface = Color(0xFF242428),
    sidebar = Color(0xFF141416),
    fg = Color(0xFFF2F2F7),
    muted = Color(0xFF93939A),
    line = Color(0xFF333338),
    check = Color(0xFF4A4A50),
    scrim = Color(0x80000000),
    accent = DarkAccent,
    accentFill = Color(0xFF3474D4),
    onAccent = Color(0xFFFFFFFF),
    tint = DarkAccent.copy(alpha = 0.16f),
    red = Color(0xFFFF6B5E),
    errorFill = Color(0xFFD6463A),
    ok = Color(0xFF4CC27A),
    inbox = Color(0xFF6AA5EC),
    today = Color(0xFFF2C230),
    upcoming = Color(0xFFFF6B5E),
    someday = Color(0xFFC9A676),
    logbook = Color(0xFF5CC58C),
    evening = Color(0xFF8484F0),
    area = mapOf(
        "red" to Color(0xFFFF6369),
        "orange" to Color(0xFFFF9047),
        "yellow" to Color(0xFFF2C230),
        "green" to Color(0xFF5CC56B),
        "mint" to Color(0xFF3CCFBA),
        "blue" to Color(0xFF5B9BF5),
        "indigo" to Color(0xFF8484F0),
        "purple" to Color(0xFFB98AF0),
        "pink" to Color(0xFFF272AE),
    ),
)

/** The spacing scale of DESIGN.md. */
object Space {
    val s0 = 2.dp
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 24.dp
    val s6 = 32.dp
    val s7 = 48.dp

    /** The task circle. */
    val check = 20.dp

    /** A row's side inset on a phone: the pane margin of DESIGN.md. */
    val rowX = 16.dp

    /** The gap from a row's icon to its text. */
    val rowGap = 12.dp
}

/**
 * The type scale of DESIGN.md, one step up for a touch screen: the web's
 * 15px body is 16sp here, the size DESIGN.md itself asks for on phones and
 * the body size of Material.
 */
object Type {
    val xs = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val sm = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val md = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val lg = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val xl = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)

    /** Group titles, daypart headings, section labels: small, strong, muted. */
    val section = sm.copy(fontWeight = FontWeight.SemiBold)
    val nav = md.copy(fontWeight = FontWeight.Medium)
}

private val DingenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

private val DingenTypography = Typography().let { base ->
    base.copy(
        bodyLarge = Type.md,
        bodyMedium = Type.sm,
        bodySmall = Type.xs,
        titleLarge = Type.lg,
        titleMedium = Type.md.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = Type.section,
        headlineMedium = Type.xl,
        labelLarge = Type.sm.copy(fontWeight = FontWeight.SemiBold),
        labelMedium = Type.xs.copy(fontWeight = FontWeight.Medium),
        labelSmall = Type.xs,
    )
}

private val LocalDingenColors = staticCompositionLocalOf { LightDingenColors }

object DingenTheme {
    val colors: DingenColors
        @Composable @ReadOnlyComposable
        get() = LocalDingenColors.current
}

@Composable
fun DingenTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) DarkDingenColors else LightDingenColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accentFill, onPrimary = c.onAccent, primaryContainer = c.tint, onPrimaryContainer = c.fg,
            secondary = c.accent, onSecondary = c.onAccent, // Selected chips and the like: the accent's tint, so they show on sheets too.
            secondaryContainer = c.tint.compositeOver(c.surface), onSecondaryContainer = c.fg,
            tertiary = c.accent, onTertiary = c.onAccent,
            background = c.bg, onBackground = c.fg, surface = c.bg, onSurface = c.fg,
            surfaceVariant = c.surface, onSurfaceVariant = c.muted,
            surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface,
            outline = c.check, outlineVariant = c.line, scrim = c.scrim,
            error = c.red, onError = c.onAccent, errorContainer = c.errorFill, onErrorContainer = c.onAccent,
        )
    } else {
        lightColorScheme(
            primary = c.accentFill, onPrimary = c.onAccent, primaryContainer = c.tint, onPrimaryContainer = c.fg,
            secondary = c.accent, onSecondary = c.onAccent, // Selected chips and the like: the accent's tint, so they show on sheets too.
            secondaryContainer = c.tint.compositeOver(c.surface), onSecondaryContainer = c.fg,
            tertiary = c.accent, onTertiary = c.onAccent,
            background = c.bg, onBackground = c.fg, surface = c.bg, onSurface = c.fg,
            surfaceVariant = c.surface, onSurfaceVariant = c.muted,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface,
            outline = c.check, outlineVariant = c.line, scrim = c.scrim,
            error = c.red, onError = c.onAccent, errorContainer = c.errorFill, onErrorContainer = c.onAccent,
        )
    }
    CompositionLocalProvider(LocalDingenColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = DingenTypography, shapes = DingenShapes, content = content)
    }
}
