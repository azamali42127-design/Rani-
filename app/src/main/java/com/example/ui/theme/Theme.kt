package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val RaniDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = MidnightIndigo,
    primaryContainer = Color(0xFF0E3A4D),
    onPrimaryContainer = Color(0xFFB6F6FF),
    secondary = NeonViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF35195E),
    onSecondaryContainer = Color(0xFFEBD4FF),
    tertiary = LotusCoral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF4C1438),
    onTertiaryContainer = Color(0xFFFFD6EC),
    background = MidnightIndigo,
    onBackground = InkLight,
    surface = VelvetSurface,
    onSurface = InkLight,
    surfaceVariant = VelvetSurfaceHigh,
    onSurfaceVariant = InkMuted,
    surfaceContainerHigh = VelvetSurfaceHigh,
    surfaceContainerHighest = VelvetSurfaceHighest,
    outline = OutlineNight,
    error = CrimsonAlert,
    onError = Color.White
)

private val RaniLightColorScheme = lightColorScheme(
    primary = SaffronPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = LotusSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFCE7F3),
    onSecondaryContainer = Color(0xFF500724),
    tertiary = TealTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFFAFE),
    onTertiaryContainer = Color(0xFF083344),
    background = DaylightBg,
    onBackground = RoyalIndigoInk,
    surface = DaylightSurface,
    onSurface = RoyalIndigoInk,
    surfaceVariant = DaylightSurfaceVar,
    onSurfaceVariant = Color(0xFF524973),
    outline = Color(0xFFD5CCE8),
    error = CrimsonAlert,
    onError = Color.White
)

val RaniShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun RaniAiTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> RaniDarkColorScheme
        else -> RaniLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RaniTypography,
        shapes = RaniShapes,
        content = content
    )
}
