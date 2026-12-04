package com.sierra.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sierra.launcher.data.db.ThemePreset
import java.util.Locale

@Immutable
data class ZunePalette(
    val preset: ThemePreset,
    val background: Color,
    val sheetSurface: Color,
    val cardSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val dimmedPivotText: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val borderHairline: Color,
    val isMinimalOled: Boolean
) {
    val accentBrush: Brush
        get() = Brush.horizontalGradient(listOf(primaryAccent, secondaryAccent))
}

object ZunePalettes {
    fun forPreset(preset: ThemePreset, forcePureOledBlack: Boolean = false): ZunePalette {
        if (preset == ThemePreset.OLED_BW) {
            return ZunePalette(
                preset = ThemePreset.OLED_BW,
                background = Color(0xFF000000),
                sheetSurface = Color(0xFF080808),
                cardSurface = Color(0xFF111111),
                primaryText = Color(0xFFFFFFFF),
                secondaryText = Color(0xFF9A9A9E),
                dimmedPivotText = Color(0xFF3A3A3E),
                primaryAccent = Color(0xFFFFFFFF),
                secondaryAccent = Color(0xFFB0B0B5),
                borderHairline = Color(0xFF2C2C2E),
                isMinimalOled = true
            )
        }

        val base = when (preset) {
            ThemePreset.ZUNE_MAGENTA_ORANGE -> ZunePalette(
                preset = preset,
                background = Color(0xFF0D0D11),
                sheetSurface = Color(0xFF14141B),
                cardSurface = Color(0xFF1C1C26),
                primaryText = Color(0xFFF5F5F7),
                secondaryText = Color(0xFF9898A6),
                dimmedPivotText = Color(0xFF464654),
                primaryAccent = Color(0xFFE91E8C),
                secondaryAccent = Color(0xFFFF6A00),
                borderHairline = Color(0xFF2A2A36),
                isMinimalOled = false
            )

            ThemePreset.TEAL_CYAN -> ZunePalette(
                preset = preset,
                background = Color(0xFF0A0F14),
                sheetSurface = Color(0xFF101820),
                cardSurface = Color(0xFF17222D),
                primaryText = Color(0xFFF2F8FA),
                secondaryText = Color(0xFF8AA2B0),
                dimmedPivotText = Color(0xFF3A4E5C),
                primaryAccent = Color(0xFF00E5FF),
                secondaryAccent = Color(0xFF00BFA5),
                borderHairline = Color(0xFF223542),
                isMinimalOled = false
            )

            ThemePreset.AMBER_GOLD -> ZunePalette(
                preset = preset,
                background = Color(0xFF100E0A),
                sheetSurface = Color(0xFF1A1610),
                cardSurface = Color(0xFF241E16),
                primaryText = Color(0xFFFAF6F0),
                secondaryText = Color(0xFFA89C8A),
                dimmedPivotText = Color(0xFF52483A),
                primaryAccent = Color(0xFFFFB300),
                secondaryAccent = Color(0xFFFF6D00),
                borderHairline = Color(0xFF362E22),
                isMinimalOled = false
            )

            ThemePreset.COBALT_VIOLET -> ZunePalette(
                preset = preset,
                background = Color(0xFF0B0C14),
                sheetSurface = Color(0xFF131524),
                cardSurface = Color(0xFF1B1E32),
                primaryText = Color(0xFFF4F5FC),
                secondaryText = Color(0xFF9499B8),
                dimmedPivotText = Color(0xFF424766),
                primaryAccent = Color(0xFF7C4DFF),
                secondaryAccent = Color(0xFF448AFF),
                borderHairline = Color(0xFF292D47),
                isMinimalOled = false
            )

            ThemePreset.CRIMSON_CORAL -> ZunePalette(
                preset = preset,
                background = Color(0xFF120B0D),
                sheetSurface = Color(0xFF1C1215),
                cardSurface = Color(0xFF26181C),
                primaryText = Color(0xFFFAF2F4),
                secondaryText = Color(0xFFAD9399),
                dimmedPivotText = Color(0xFF573F45),
                primaryAccent = Color(0xFFFF1744),
                secondaryAccent = Color(0xFFFF6E40),
                borderHairline = Color(0xFF3B262B),
                isMinimalOled = false
            )

            ThemePreset.EMERALD_LIME -> ZunePalette(
                preset = preset,
                background = Color(0xFF0A110D),
                sheetSurface = Color(0xFF111C15),
                cardSurface = Color(0xFF18271E),
                primaryText = Color(0xFFF2FAF5),
                secondaryText = Color(0xFF8CA896),
                dimmedPivotText = Color(0xFF3C5445),
                primaryAccent = Color(0xFF00E676),
                secondaryAccent = Color(0xFFAEEA00),
                borderHairline = Color(0xFF23382B),
                isMinimalOled = false
            )

            ThemePreset.OLED_BW -> error("Handled above")
        }

        return if (forcePureOledBlack) {
            base.copy(background = Color.Black)
        } else {
            base
        }
    }
}

val ZuneTypography = Typography(
    // Thin oversized clock on Primary Landing Menu
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Thin,
        fontSize = 76.sp,
        lineHeight = 80.sp,
        letterSpacing = (-2.0).sp
    ),
    // Zune HD bold lowercase pivot header ("home", "media", "calendar", "all apps")
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp
    ),
    // Section headers in Settings / Sheets
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.6).sp
    ),
    // Classic Zune vertical shortcut list item ("messages", "podcasts", "slack")
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    // All Apps item & Settings item title
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    // Date / Battery / Weather row
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    )
)

val LocalZunePalette = staticCompositionLocalOf {
    ZunePalettes.forPreset(ThemePreset.ZUNE_MAGENTA_ORANGE)
}

val LocalForceLowercase = staticCompositionLocalOf { true }

object ZuneTheme {
    val palette: ZunePalette
        @Composable
        @ReadOnlyComposable
        get() = LocalZunePalette.current

    val forceLowercase: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalForceLowercase.current
}

@Composable
fun String.zuneCased(): String {
    return if (LocalForceLowercase.current) this.lowercase(Locale.getDefault()) else this
}

@Composable
fun SierraZuneTheme(
    preset: ThemePreset,
    forcePureOledBlack: Boolean = false,
    forceLowercase: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = ZunePalettes.forPreset(preset, forcePureOledBlack)
    val colorScheme = darkColorScheme(
        primary = palette.primaryAccent,
        onPrimary = Color.Black,
        secondary = palette.secondaryAccent,
        onSecondary = Color.Black,
        background = palette.background,
        onBackground = palette.primaryText,
        surface = palette.sheetSurface,
        onSurface = palette.primaryText,
        surfaceVariant = palette.cardSurface,
        onSurfaceVariant = palette.secondaryText,
        outline = palette.borderHairline
    )

    CompositionLocalProvider(
        LocalZunePalette provides palette,
        LocalForceLowercase provides forceLowercase
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZuneTypography,
            content = content
        )
    }
}
