package eu.darken.capod.common.theming

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private val night = darkColorScheme(
    background = Color(0xFF0C0D12), surface = Color(0xFF0C0D12),
    surfaceContainerLowest = Color(0xFF090A0E), surfaceContainerLow = Color(0xFF191B23),
    surfaceContainer = Color(0xFF21242E), surfaceContainerHigh = Color(0xFF272B38),
    surfaceContainerHighest = Color(0xFF313543), surfaceVariant = Color(0xFF353948),
    primary = Color(0xFFB8BDFF), onPrimary = Color(0xFF171D50),
    primaryContainer = Color(0xFF343E78), onPrimaryContainer = Color(0xFFE2E5FF),
    secondary = Color(0xFF9CE7D2), onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF253E3D), onSecondaryContainer = Color(0xFFABF1DD),
    onSurface = Color(0xFFF7F7FC), onSurfaceVariant = Color(0xFFBBC0D1),
    outlineVariant = Color(0xFF323644), outline = Color(0xFF85899B),
)

private val airShapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CapodTheme(
    state: ThemeState = ThemeState(),
    content: @Composable () -> Unit,
) {
    val darkTheme = when (state.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val dynamicColors = state.style == ThemeStyle.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val context = LocalContext.current
    val colorScheme = remember(state, darkTheme, dynamicColors) {
        when {
            dynamicColors && darkTheme -> dynamicDarkColorScheme(context)
            dynamicColors && !darkTheme -> dynamicLightColorScheme(context)
            darkTheme && state.style == ThemeStyle.DEFAULT && state.color == ThemeColor.BLUE -> night
            darkTheme -> ThemeColorProvider.getDarkColorScheme(state.color, state.style)
            else -> ThemeColorProvider.getLightColorScheme(state.color, state.style)
        }
    }

    val palette = if (darkTheme) colorScheme.copy(
        background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0D0D0F),
        surfaceContainer = Color(0xFF151517), surfaceContainerHigh = Color(0xFF1E1E21),
        surfaceContainerHighest = Color(0xFF29292D), surfaceTint = Color.Transparent,
    ) else colorScheme
    CompositionLocalProvider(
        LocalBatteryColors provides if (darkTheme) BatteryColors.Dark else BatteryColors.Light,
    ) {
        MaterialTheme(
            colorScheme = palette,
            shapes = airShapes,
            typography = MaterialTheme.typography.run {
                copy(
                    headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
                    titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
                    titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            },
            content = content,
        )
    }
}
