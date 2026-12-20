package com.neuraldeck.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neuraldeck.app.R
import com.neuraldeck.app.model.ThemeMode

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val IbmPlexMonoFamily = FontFamily(
    Font(R.font.ibm_plex_mono, FontWeight.Normal),
    Font(R.font.ibm_plex_mono, FontWeight.Medium),
    Font(R.font.ibm_plex_mono, FontWeight.SemiBold),
    Font(R.font.ibm_plex_mono, FontWeight.Bold)
)

@Immutable
data class DeckPalette(
    val isDark: Boolean,
    val voidBg: Color,
    val panel: Color,
    val panelAlt: Color,
    val canvas: Color,
    val cartridge: Color,
    val cartridgeSelected: Color,
    val cartridgeHuman: Color,
    val subcard: Color,
    val graveCard: Color,
    val graveBorder: Color,
    val inputBg: Color,
    val border: Color,
    val borderStrong: Color,
    val shadow: Color,
    val gridLine: Color,
    val gridDot: Color,
    val text: Color,
    val textBody: Color,
    val textMuted: Color,
    val textFaint: Color,
    val cyan: Color,
    val cyanBtnBg: Color,
    val cyanBtnBorder: Color,
    val cyanBtnText: Color,
    val cyanSoft: Color,
    val magenta: Color,
    val magentaBg: Color,
    val magentaSoft: Color,
    val magentaTextSoft: Color,
    val green: Color,
    val greenBg: Color,
    val greenSoft: Color,
    val greenTextSoft: Color,
    val crimson: Color,
    val crimsonBg: Color,
    val amber: Color,
    val amberBg: Color,
    val chipActiveBg: Color,
    val chipIdleBg: Color,
    val tabShortlistBg: Color,
    val tabGraveBg: Color,
    val tabTuningBg: Color
)

val DarkDeckPalette = DeckPalette(
    isDark = true,
    voidBg = Color(0xFF080A12),
    panel = Color(0xFF0F1424),
    panelAlt = Color(0xFF0B101E),
    canvas = Color(0xD10A0F1D),
    cartridge = Color(0xFF151D33),
    cartridgeSelected = Color(0xFF1C2847),
    cartridgeHuman = Color(0xFF13222B),
    subcard = Color(0xFF131B2F),
    graveCard = Color(0xFF161221),
    graveBorder = Color(0xFF3A1E2D),
    inputBg = Color(0xFF05070D),
    border = Color(0xFF273659),
    borderStrong = Color(0xFF3B5284),
    shadow = Color(0xFF030408),
    gridLine = Color(0x1400F0FF),
    gridDot = Color(0x3000F0FF),
    text = Color(0xFFECF6FF),
    textBody = Color(0xFFD8E7F8),
    textMuted = Color(0xFF8DA4C7),
    textFaint = Color(0xFF6D85AB),
    cyan = Color(0xFF00F0FF),
    cyanBtnBg = Color(0xFF00F0FF),
    cyanBtnBorder = Color(0xFFECF6FF),
    cyanBtnText = Color(0xFF050811),
    cyanSoft = Color(0x1200F0FF),
    magenta = Color(0xFFFF2E93),
    magentaBg = Color(0xFF240B1C),
    magentaSoft = Color(0x26FF2E93),
    magentaTextSoft = Color(0xFFFF8DC7),
    green = Color(0xFF39FF88),
    greenBg = Color(0xFF0D241B),
    greenSoft = Color(0x1A39FF88),
    greenTextSoft = Color(0xFF8FFFC0),
    crimson = Color(0xFFFF3864),
    crimsonBg = Color(0xFF260A15),
    amber = Color(0xFFFFB800),
    amberBg = Color(0x1AFFB800),
    chipActiveBg = Color(0xFF1B324A),
    chipIdleBg = Color(0xFF11182B),
    tabShortlistBg = Color(0xFF152238),
    tabGraveBg = Color(0xFF24101B),
    tabTuningBg = Color(0xFF10221C)
)

val LightDeckPalette = DeckPalette(
    isDark = false,
    voidBg = Color(0xFFEEF2F8),
    panel = Color(0xFFF8FAFD),
    panelAlt = Color(0xFFE7EDF6),
    canvas = Color(0xE0F8FAFD),
    cartridge = Color(0xFFFFFFFF),
    cartridgeSelected = Color(0xFFFDF0F7),
    cartridgeHuman = Color(0xFFEFFBF5),
    subcard = Color(0xFFF1F5FB),
    graveCard = Color(0xFFFFF5F7),
    graveBorder = Color(0xFFE598AC),
    inputBg = Color(0xFFFFFFFF),
    border = Color(0xFFA3B5CD),
    borderStrong = Color(0xFF6D83A3),
    shadow = Color(0x240F172A),
    gridLine = Color(0x140369A1),
    gridDot = Color(0x380369A1),
    text = Color(0xFF0F172A),
    textBody = Color(0xFF1E293B),
    textMuted = Color(0xFF475569),
    textFaint = Color(0xFF4B5C74),
    cyan = Color(0xFF0369A1),
    cyanBtnBg = Color(0xFF0369A1),
    cyanBtnBorder = Color(0xFF075985),
    cyanBtnText = Color(0xFFFFFFFF),
    cyanSoft = Color(0x170284C7),
    magenta = Color(0xFFBE185D),
    magentaBg = Color(0xFFFDF2F8),
    magentaSoft = Color(0x1ABE185D),
    magentaTextSoft = Color(0xFF9D174D),
    green = Color(0xFF047857),
    greenBg = Color(0xFFECFDF5),
    greenSoft = Color(0x1A047857),
    greenTextSoft = Color(0xFF065F46),
    crimson = Color(0xFFBE123C),
    crimsonBg = Color(0xFFFFF1F2),
    amber = Color(0xFFB45309),
    amberBg = Color(0x1AB45309),
    chipActiveBg = Color(0xFFE0F2FE),
    chipIdleBg = Color(0xFFEEF3F9),
    tabShortlistBg = Color(0xFFE0F2FE),
    tabGraveBg = Color(0xFFFFE4E8),
    tabTuningBg = Color(0xFFDCFCE7)
)

val LocalDeckColors = staticCompositionLocalOf { DarkDeckPalette }

val DeckTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp
    ),
    titleMedium = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    titleSmall = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = IbmPlexMonoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

val CyberShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

@Composable
fun NeuralDeckTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val palette = if (themeMode == ThemeMode.DARK) DarkDeckPalette else LightDeckPalette
    val colorScheme = if (themeMode == ThemeMode.DARK) {
        darkColorScheme(
            primary = palette.cyan,
            onPrimary = palette.cyanBtnText,
            secondary = palette.magenta,
            onSecondary = Color.White,
            tertiary = palette.green,
            onTertiary = palette.cyanBtnText,
            background = palette.voidBg,
            onBackground = palette.text,
            surface = palette.panel,
            onSurface = palette.text,
            surfaceVariant = palette.cartridge,
            onSurfaceVariant = palette.textMuted,
            outline = palette.border,
            error = palette.crimson,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = palette.cyan,
            onPrimary = palette.cyanBtnText,
            secondary = palette.magenta,
            onSecondary = Color.White,
            tertiary = palette.green,
            onTertiary = Color.White,
            background = palette.voidBg,
            onBackground = palette.text,
            surface = palette.panel,
            onSurface = palette.text,
            surfaceVariant = palette.cartridge,
            onSurfaceVariant = palette.textMuted,
            outline = palette.border,
            error = palette.crimson,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalDeckColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DeckTypography,
            shapes = CyberShapes,
            content = content
        )
    }
}
