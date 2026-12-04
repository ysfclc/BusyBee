package com.ysfclc.busybee.drivercommandcentre

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class BusyBeeColorTokens(
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val accent: Color,
    val accentContrast: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val scrim: Color
)

private val LightBusyBeeColors = BusyBeeColorTokens(
    surface = Color(0xFFF5F7F5),
    surfaceRaised = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFE9EFEB),
    border = Color(0xFFD9E2DC),
    textPrimary = Color(0xFF17231D),
    textSecondary = Color(0xFF52645A),
    textDisabled = Color(0xFF65736A),
    accent = Color(0xFF176B4A),
    accentContrast = Color(0xFFFFFFFF),
    success = Color(0xFF18794E),
    warning = Color(0xFF98600A),
    danger = Color(0xFFB42332),
    info = Color(0xFF245DA8),
    scrim = Color(0x66101714)
)

private val DarkBusyBeeColors = BusyBeeColorTokens(
    surface = Color(0xFF101714),
    surfaceRaised = Color(0xFF19231E),
    surfaceSunken = Color(0xFF0C1210),
    border = Color(0xFF2B3A32),
    textPrimary = Color(0xFFF1F6F2),
    textSecondary = Color(0xFFB2C0B7),
    textDisabled = Color(0xFF829188),
    accent = Color(0xFF7BD5A6),
    accentContrast = Color(0xFF0C2117),
    success = Color(0xFF75D6A0),
    warning = Color(0xFFF3C46B),
    danger = Color(0xFFFF8790),
    info = Color(0xFF8BB9FF),
    scrim = Color(0x99000000)
)

val LocalBusyBeeColors = staticCompositionLocalOf { LightBusyBeeColors }

enum class BusyBeeDensity { Comfortable, Compact }
val LocalBusyBeeDensity = staticCompositionLocalOf { BusyBeeDensity.Comfortable }

object BusyBeeSpace {
    val x1 = 4.dp
    val x2 = 8.dp
    val x3 = 12.dp
    val x4 = 16.dp
    val x5 = 24.dp
    val x6 = 32.dp
    val x7 = 40.dp
    val x8 = 48.dp
    val screenGutter = 20.dp
}

object BusyBeeLayout {
    val contentMaxWidth = 880.dp
}

object BusyBeeElevation {
    val none = 0.dp
}

object BusyBeeShape {
    val control = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(12.dp)
    val largeCard = RoundedCornerShape(16.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val pill = RoundedCornerShape(50)
}

object BusyBeeMotion {
    const val controlFeedbackMs = 140
    const val localTransitionMs = 220
    const val screenTransitionMs = 300
}

private val BusyBeeTypography = Typography(
    displayLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

private val BusyBeeShapes = Shapes(
    small = BusyBeeShape.control,
    medium = BusyBeeShape.card,
    large = BusyBeeShape.largeCard,
    extraLarge = BusyBeeShape.sheet
)

@Composable
fun BusyBeeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    density: BusyBeeDensity = BusyBeeDensity.Comfortable,
    content: @Composable () -> Unit
) {
    val tokens = if (darkTheme) DarkBusyBeeColors else LightBusyBeeColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.accentContrast,
            background = tokens.surface,
            onBackground = tokens.textPrimary,
            surface = tokens.surfaceRaised,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.surfaceSunken,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.border,
            error = tokens.danger,
            onError = tokens.accentContrast
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.accentContrast,
            background = tokens.surface,
            onBackground = tokens.textPrimary,
            surface = tokens.surfaceRaised,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.surfaceSunken,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.border,
            error = tokens.danger,
            onError = tokens.accentContrast
        )
    }

    CompositionLocalProvider(
        LocalBusyBeeColors provides tokens,
        LocalBusyBeeDensity provides density
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = BusyBeeTypography,
            shapes = BusyBeeShapes,
            content = content
        )
    }
}
