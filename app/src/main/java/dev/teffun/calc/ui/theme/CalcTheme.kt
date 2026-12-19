package dev.teffun.calc.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

object CalcPalette {
    val Background = Color(0xFF0B0C0E)
    val DisplaySurface = Color(0xFF191B1F)
    val DisplayHighlight = Color(0xFF262A30)
    val DisplayBorder = Color(0xFF2A2E35)

    val CardContainer = Color(0xFF17191C)
    val CardContainerHigh = Color(0xFF22252A)

    val KeyDigit = Color(0xFF23262B)
    val KeyDigitPressed = Color(0xFF353940)
    val KeyUtility = Color(0xFF33373D)
    val KeyUtilityPressed = Color(0xFF454A52)
    val KeyOperator = Color(0xFF3F434A)
    val KeyOperatorPressed = Color(0xFF535861)
    val KeyOperatorActive = Color(0xFFE7E9ED)
    val KeyOperatorActiveInk = Color(0xFF0F1113)
    val KeyEquals = Color(0xFFECEEF1)
    val KeyEqualsPressed = Color(0xFFD2D6DC)
    val KeyEqualsInk = Color(0xFF0E1012)

    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFFA2A7B0)
    val TextMuted = Color(0xFF6E737C)
    val Hairline = Color(0xFF2B2E34)
    val ErrorSoft = Color(0xFFC5CAD1)
}

private val CalcDarkColorScheme = darkColorScheme(
    primary = CalcPalette.KeyEquals,
    onPrimary = CalcPalette.KeyEqualsInk,
    primaryContainer = CalcPalette.KeyOperator,
    onPrimaryContainer = CalcPalette.TextPrimary,
    secondary = Color(0xFFD0D4DA),
    onSecondary = Color(0xFF141618),
    secondaryContainer = CalcPalette.KeyUtility,
    onSecondaryContainer = CalcPalette.TextPrimary,
    tertiary = Color(0xFFB4B9C1),
    onTertiary = Color(0xFF121416),
    tertiaryContainer = Color(0xFF2C2F34),
    onTertiaryContainer = CalcPalette.TextPrimary,
    background = CalcPalette.Background,
    onBackground = CalcPalette.TextPrimary,
    surface = CalcPalette.Background,
    onSurface = CalcPalette.TextPrimary,
    surfaceVariant = CalcPalette.CardContainerHigh,
    onSurfaceVariant = CalcPalette.TextSecondary,
    surfaceContainerLowest = Color(0xFF090A0B),
    surfaceContainerLow = CalcPalette.DisplaySurface,
    surfaceContainer = CalcPalette.CardContainer,
    surfaceContainerHigh = CalcPalette.CardContainerHigh,
    surfaceContainerHighest = CalcPalette.KeyDigit,
    outline = Color(0xFF474C54),
    outlineVariant = CalcPalette.Hairline,
    error = Color(0xFFE0E2E6),
    onError = Color(0xFF141618)
)

private val BaseTypography = Typography()

val CalcTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = FontFamily.Default, fontFeatureSettings = "tnum, lnum"),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = FontFamily.Default),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = FontFamily.Default),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = FontFamily.Default),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium)
)

val CalcShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun CalcTheme(
    content: @Composable () -> Unit
) {
    MaterialExpressiveTheme(
        colorScheme = CalcDarkColorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = CalcShapes,
        typography = CalcTypography,
        content = content
    )
}
