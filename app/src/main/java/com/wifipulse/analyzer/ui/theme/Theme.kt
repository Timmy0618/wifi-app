package com.wifipulse.analyzer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ExpressiveDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9BB4FF),
    onPrimary = Color(0xFF0A2463),
    primaryContainer = Color(0xFF1F3B8F),
    onPrimaryContainer = Color(0xFFDDE6FF),
    secondary = Color(0xFF63E6BE),
    onSecondary = Color(0xFF003828),
    secondaryContainer = Color(0xFF0E523E),
    onSecondaryContainer = Color(0xFFC2FCE8),
    tertiary = Color(0xFFFFB580),
    onTertiary = Color(0xFF4F2200),
    tertiaryContainer = Color(0xFF733505),
    onTertiaryContainer = Color(0xFFFFDCC4),
    background = Color(0xFF0D111C),
    onBackground = Color(0xFFE6EAF5),
    surface = Color(0xFF0D111C),
    onSurface = Color(0xFFE6EAF5),
    surfaceVariant = Color(0xFF1B2336),
    onSurfaceVariant = Color(0xFFB5C0D9),
    surfaceContainerLowest = Color(0xFF080B12),
    surfaceContainerLow = Color(0xFF121826),
    surfaceContainer = Color(0xFF171E30),
    surfaceContainerHigh = Color(0xFF1E273D),
    surfaceContainerHighest = Color(0xFF27324D),
    outline = Color(0xFF44506E),
    outlineVariant = Color(0xFF2B354F),
    error = Color(0xFFFF8A80),
    errorContainer = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val ExpressiveLightColorScheme = lightColorScheme(
    primary = Color(0xFF2E54D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE6FF),
    onPrimaryContainer = Color(0xFF0A216B),
    secondary = Color(0xFF006C51),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF9AF6D8),
    onSecondaryContainer = Color(0xFF002117),
    tertiary = Color(0xFF9C4500),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBC7),
    onTertiaryContainer = Color(0xFF331200),
    background = Color(0xFFF6F8FF),
    onBackground = Color(0xFF141B2D),
    surface = Color(0xFFF6F8FF),
    onSurface = Color(0xFF141B2D),
    surfaceVariant = Color(0xFFE2E8F8),
    onSurfaceVariant = Color(0xFF434E68),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4FF),
    surfaceContainer = Color(0xFFE8EEFC),
    surfaceContainerHigh = Color(0xFFDFE6F7),
    surfaceContainerHighest = Color(0xFFD5DEF2),
    outline = Color(0xFF727D99),
    outlineVariant = Color(0xFFC3CCE3)
)

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

val ExpressiveTypography = Typography(
    displayMedium = TextStyle(
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp
    ),
    displaySmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

object SignalColors {
    val Excellent = Color(0xFF2BD999)
    val Good = Color(0xFF56C2FF)
    val Moderate = Color(0xFFFFC15E)
    val Weak = Color(0xFFFF6B7A)

    val ChartPalette = listOf(
        Color(0xFF5CE1E6),
        Color(0xFF9D8BFF),
        Color(0xFFFF7EB6),
        Color(0xFF4ADE80),
        Color(0xFFFFB84D),
        Color(0xFF60A5FA),
        Color(0xFFF87171),
        Color(0xFFA3E635),
        Color(0xFFE879F9),
        Color(0xFF2DD4BF)
    )

    fun forRssi(rssiDbm: Int): Color = when {
        rssiDbm >= -55 -> Excellent
        rssiDbm >= -68 -> Good
        rssiDbm >= -80 -> Moderate
        else -> Weak
    }

    fun forScore(score: Int): Color = when {
        score >= 82 -> Excellent
        score >= 62 -> Good
        score >= 40 -> Moderate
        else -> Weak
    }

    fun forBssid(bssid: String): Color {
        val idx = (bssid.hashCode() and Int.MAX_VALUE) % ChartPalette.size
        return ChartPalette[idx]
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WifiPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ExpressiveDarkColorScheme
        else -> ExpressiveLightColorScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        motionScheme = MotionScheme.expressive(),
        content = content
    )
}
