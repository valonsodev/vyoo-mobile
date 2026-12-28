package dev.valonso.vyoo.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.valonso.vyoo.data.prefs.ThemeMode
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme

/**
 * Vitesse Dark palette shared with vyoo-desktop (its theme.toml).
 */
object VyooColors {
    val Background = Color(0xFF121212)
    val Surface = Color(0xFF1A1919)
    val SurfaceRaised = Color(0xFF242322)
    val SurfaceHover = Color(0xFF2A2A28)
    val Border = Color(0xFF2C2C2A)
    val BorderSubtle = Color(0xFF1E1E1D)
    val BorderHover = Color(0xFF3B3A38)

    val TextPrimary = Color(0xFFCECABE)
    val TextSecondary = Color(0xFFBBB8AD)
    val TextMuted = Color(0xFF928F87)
    val TextOnMedia = Color(0xFFF4F0E5)

    val Accent = Color(0xFF4D9375)
    val AccentHover = Color(0xFF5DA994)
    val AccentText = Color(0xFF121212)
    val AccentContainer = Color(0xFF24392F)
    val Error = Color(0xFFCB7676)
    val ProgressTrack = Color(0x33CECABE)
    val BadgeBackground = Color(0xD9121212)
    val ThumbnailPlayBg = Color(0xB8121212)

    // Vitesse Light (daytime phone browsing)
    val LightBackground = Color(0xFFF8F7F4)
    val LightSurface = Color(0xFFEFEEE9)
    val LightSurfaceHigh = Color(0xFFE5E4DD)
    val LightAccent = Color(0xFF2E6B52)
    val LightAccentContainer = Color(0xFFD5EBE0)
    val LightText = Color(0xFF1F1E1C)
    val LightMuted = Color(0xFF64625C)
}

private val VyooDarkColorScheme = darkColorScheme(
    primary = VyooColors.Accent,
    onPrimary = VyooColors.AccentText,
    primaryContainer = VyooColors.AccentContainer,
    onPrimaryContainer = VyooColors.TextPrimary,
    secondary = VyooColors.AccentHover,
    onSecondary = VyooColors.AccentText,
    secondaryContainer = VyooColors.SurfaceRaised,
    onSecondaryContainer = VyooColors.TextPrimary,
    background = VyooColors.Background,
    onBackground = VyooColors.TextPrimary,
    surface = VyooColors.Background,
    onSurface = VyooColors.TextPrimary,
    surfaceVariant = VyooColors.Surface,
    onSurfaceVariant = VyooColors.TextMuted,
    surfaceContainerLowest = VyooColors.Background,
    surfaceContainerLow = Color(0xFF161615),
    surfaceContainer = VyooColors.Surface,
    surfaceContainerHigh = VyooColors.SurfaceRaised,
    surfaceContainerHighest = VyooColors.SurfaceHover,
    outline = VyooColors.BorderHover,
    outlineVariant = VyooColors.Border,
    error = VyooColors.Error,
    onError = VyooColors.Background,
)

private val VyooLightColorScheme = lightColorScheme(
    primary = VyooColors.LightAccent,
    onPrimary = Color.White,
    primaryContainer = VyooColors.LightAccentContainer,
    onPrimaryContainer = Color(0xFF0E2B1E),
    secondary = VyooColors.LightAccent,
    onSecondary = Color.White,
    secondaryContainer = VyooColors.LightSurfaceHigh,
    onSecondaryContainer = VyooColors.LightText,
    background = VyooColors.LightBackground,
    onBackground = VyooColors.LightText,
    surface = VyooColors.LightBackground,
    onSurface = VyooColors.LightText,
    surfaceVariant = VyooColors.LightSurface,
    onSurfaceVariant = VyooColors.LightMuted,
    surfaceContainer = VyooColors.LightSurface,
    surfaceContainerHigh = VyooColors.LightSurfaceHigh,
    outline = Color(0xFFC5C2B8),
    outlineVariant = Color(0xFFDAD7CE),
    error = Color(0xFFB33A3A),
    onError = Color.White,
)

private val VyooTvDarkColorScheme = tvDarkColorScheme(
    primary = VyooColors.Accent,
    onPrimary = VyooColors.AccentText,
    primaryContainer = VyooColors.AccentContainer,
    onPrimaryContainer = VyooColors.TextPrimary,
    secondary = VyooColors.AccentHover,
    onSecondary = VyooColors.AccentText,
    secondaryContainer = VyooColors.SurfaceRaised,
    onSecondaryContainer = VyooColors.TextPrimary,
    background = VyooColors.Background,
    onBackground = VyooColors.TextPrimary,
    surface = VyooColors.Background,
    onSurface = VyooColors.TextPrimary,
    surfaceVariant = VyooColors.Surface,
    onSurfaceVariant = VyooColors.TextMuted,
    border = VyooColors.Border,
    borderVariant = VyooColors.BorderSubtle,
    error = VyooColors.Error,
    onError = VyooColors.Background,
)

private fun vyooTypography(isTv: Boolean): Typography {
    val scale = if (isTv) 1.08f else 1.0f
    return Typography(
        displaySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (34 * scale).sp,
            lineHeight = (40 * scale).sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (28 * scale).sp,
            lineHeight = (34 * scale).sp,
            letterSpacing = (-0.3).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22 * scale).sp,
            lineHeight = (28 * scale).sp,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (19 * scale).sp,
            lineHeight = (24 * scale).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (16 * scale).sp,
            lineHeight = (22 * scale).sp,
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (14 * scale).sp,
            lineHeight = (19 * scale).sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (15 * scale).sp,
            lineHeight = (22 * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (14 * scale).sp,
            lineHeight = (20 * scale).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = (12 * scale).sp,
            lineHeight = (17 * scale).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (14 * scale).sp,
            lineHeight = (18 * scale).sp,
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale).sp,
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (11 * scale).sp,
            lineHeight = (14 * scale).sp,
        ),
    )
}

/**
 * Minimal-scroll BringIntoViewSpec for Android TV.
 * Unlike the platform's 30% pivot spec — which yanks already-visible hero Play buttons upward
 * and slices off hero posters and backdrops — this keeps items untouched when comfortably
 * inside the viewport and scrolls minimally with breathing margin as focus nears an edge.
 */
internal class TvComfortBringIntoViewSpec(
    private val topMarginPx: Float,
    private val bottomMarginPx: Float = topMarginPx,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        if (containerSize <= 0f) return 0f
        val topMargin = minOf(topMarginPx, containerSize * 0.14f)
        val bottomMargin = minOf(bottomMarginPx, containerSize * 0.22f)
        val trailingEdge = offset + size
        if (size >= containerSize - topMargin - bottomMargin) {
            return when {
                offset < 0f && trailingEdge > containerSize -> 0f
                offset < 0f -> offset
                trailingEdge > containerSize -> trailingEdge - containerSize
                else -> 0f
            }
        }
        return when {
            offset >= topMargin && trailingEdge <= containerSize - bottomMargin -> 0f
            offset < topMargin -> offset - topMargin
            else -> trailingEdge - (containerSize - bottomMargin)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VyooTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    isTv: Boolean = LocalIsTv.current,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = when {
        isTv -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    // Kept, as neither can be compared: new ones would recompose everything that reads the theme.
    val colors = remember(context, isTv, darkTheme, dynamicColor) {
        when {
            !isTv && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            darkTheme -> VyooDarkColorScheme
            else -> VyooLightColorScheme
        }
    }
    val typography = remember(isTv) { vyooTypography(isTv) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val density = LocalDensity.current
    val tvBringIntoViewSpec = remember(density) {
        // Larger bottom margin (~84dp) leaves clean breathing room beneath poster title & rating lines.
        TvComfortBringIntoViewSpec(
            topMarginPx = with(density) { 48.dp.toPx() },
            bottomMarginPx = with(density) { 84.dp.toPx() },
        )
    }

    CompositionLocalProvider(LocalIsTv provides isTv) {
        TvMaterialTheme(colorScheme = VyooTvDarkColorScheme) {
            MaterialExpressiveTheme(
                colorScheme = colors,
                typography = typography,
                motionScheme = MotionScheme.expressive(),
            ) {
                if (isTv) {
                    CompositionLocalProvider(
                        LocalBringIntoViewSpec provides tvBringIntoViewSpec,
                        content = content,
                    )
                } else {
                    content()
                }
            }
        }
    }
}
