package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BugLensSyntaxColors(
    val codeBackground: Color,
    val gutterBackground: Color,
    val gutterText: Color,
    val keyword: Color,
    val stringLiteral: Color,
    val comment: Color,
    val number: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffRemovedBg: Color,
    val diffRemovedText: Color,
    val infoBadgeBg: Color,
    val infoBadgeText: Color,
    val info: Color,
)

private val DarkSyntaxColors = BugLensSyntaxColors(
    codeBackground = Color(0xFF0D131E),
    gutterBackground = Color(0xFF0A0F18),
    gutterText = Color(0xFF566882),
    keyword = Color(0xFF7DD3FC),
    stringLiteral = Color(0xFF86EFAC),
    comment = Color(0xFF64748B),
    number = Color(0xFFFCD34D),
    diffAddedBg = Color(0xFF0B3025),
    diffAddedText = Color(0xFF6EE7B7),
    diffRemovedBg = Color(0xFF39141A),
    diffRemovedText = Color(0xFFFCA5A5),
    infoBadgeBg = Color(0xFF13334B),
    infoBadgeText = Color(0xFF7DD3FC),
    info = Color(0xFF38BDF8),
)

private val LightSyntaxColors = BugLensSyntaxColors(
    codeBackground = Color(0xFFF8FAFC),
    gutterBackground = Color(0xFFEEF3F8),
    gutterText = Color(0xFF64748B),
    keyword = Color(0xFF0369A1),
    stringLiteral = Color(0xFF047857),
    comment = Color(0xFF64748B),
    number = Color(0xFFB45309),
    diffAddedBg = Color(0xFFDCFCE7),
    diffAddedText = Color(0xFF166534),
    diffRemovedBg = Color(0xFFFEE2E2),
    diffRemovedText = Color(0xFF991B1B),
    infoBadgeBg = Color(0xFFE0F2FE),
    infoBadgeText = Color(0xFF0369A1),
    info = Color(0xFF0284C7),
)

val LocalSyntaxColors = staticCompositionLocalOf { DarkSyntaxColors }

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = CyanOnPrimary,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = EmeraldSecondary,
    onSecondary = EmeraldOnSecondary,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldOnContainer,
    tertiary = AmberTertiary,
    onTertiary = AmberOnTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    error = CoralError,
    onError = CoralOnError,
    errorContainer = CoralContainer,
    onErrorContainer = CoralOnContainer,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = CyanOnPrimaryLight,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = CyanOnContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = EmeraldOnSecondaryLight,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = EmeraldOnContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = AmberOnTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    error = CoralErrorLight,
    onError = CoralOnErrorLight,
    errorContainer = CoralContainerLight,
    onErrorContainer = CoralOnContainerLight,
    background = PaperBg,
    onBackground = PaperTextPrimary,
    surface = PaperSurface,
    onSurface = PaperTextPrimary,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = PaperTextSecondary,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperSurfaceLow,
    surfaceContainer = PaperSurface,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
)

val BugLensShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BugLensTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val syntaxColors = if (darkTheme) DarkSyntaxColors else LightSyntaxColors

    CompositionLocalProvider(LocalSyntaxColors provides syntaxColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BugLensTypography,
            shapes = BugLensShapes,
            content = content
        )
    }
}
