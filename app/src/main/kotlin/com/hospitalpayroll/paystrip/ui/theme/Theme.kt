package com.hospitalpayroll.paystrip.ui.theme

import android.content.res.Resources
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R

@Immutable
data class PayStripColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    val headerBg: Color,
    val primaryShadow: Color,
    val secondaryShadow: Color,
    val dangerShadow: Color,
    val red: Color,
    val redBg: Color,
    val amber: Color,
    val amberBg: Color,
    val green: Color,
    val greenBg: Color,
    val readyBorder: Color,
    val pendingBorder: Color,
    val blockedBorder: Color,
    val badgeYellow: Color,
    val badgeYellowInk: Color,
    val clipMetal: Color,
    val clipMetalDark: Color,
    val isDark: Boolean
)

val LightPayStripColors = PayStripColors(
    background = Color(0xFFEAF5F3),
    card = Color(0xFFFFFFFF),
    ink = Color(0xFF14213D),
    muted = Color(0xFF535E77),
    line = Color(0xFFDAE2E4),
    primary = Color(0xFF0B6E69),
    onPrimary = Color(0xFFFFFFFF),
    headerBg = Color(0xFF0A5C5A),
    primaryShadow = Color(0xFF05403E),
    secondaryShadow = Color(0xFFA9D3CD),
    dangerShadow = Color(0xFFEDBBB6),
    red = Color(0xFFA8261E),
    redBg = Color(0xFFFCEBEA),
    amber = Color(0xFF764700),
    amberBg = Color(0xFFFFF0D2),
    green = Color(0xFF1C6434),
    greenBg = Color(0xFFE2F2E6),
    readyBorder = Color(0xFF24843F),
    pendingBorder = Color(0xFFE5A800),
    blockedBorder = Color(0xFFC62F25),
    badgeYellow = Color(0xFFFFC845),
    badgeYellowInk = Color(0xFF3A2600),
    clipMetal = Color(0xFF9AAFB3),
    clipMetalDark = Color(0xFF6F878C),
    isDark = false
)

val DarkPayStripColors = PayStripColors(
    background = Color(0xFF0D181C),
    card = Color(0xFF152429),
    ink = Color(0xFFEBF5F3),
    muted = Color(0xFFA3B6BC),
    line = Color(0xFF263B42),
    primary = Color(0xFF36BDB5),
    onPrimary = Color(0xFF052422),
    headerBg = Color(0xFF084342),
    primaryShadow = Color(0xFF1D7A74),
    secondaryShadow = Color(0xFF1F4E4B),
    dangerShadow = Color(0xFF6E2723),
    red = Color(0xFFFF8A80),
    redBg = Color(0xFF3E1818),
    amber = Color(0xFFFFCC66),
    amberBg = Color(0xFF3D2C0A),
    green = Color(0xFF7EE09B),
    greenBg = Color(0xFF12361F),
    readyBorder = Color(0xFF47B868),
    pendingBorder = Color(0xFFF2B233),
    blockedBorder = Color(0xFFE05247),
    badgeYellow = Color(0xFFFFC845),
    badgeYellowInk = Color(0xFF3A2600),
    clipMetal = Color(0xFF6F878C),
    clipMetalDark = Color(0xFF495B5F),
    isDark = true
)

val LocalPayStripColors = staticCompositionLocalOf { LightPayStripColors }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalAppResources = staticCompositionLocalOf<Resources?> { null }
val LocalLanguageCode = staticCompositionLocalOf { "en" }

@Composable
fun appStr(@StringRes id: Int): String {
    val res = LocalAppResources.current ?: LocalContext.current.resources
    return res.getString(id)
}

@Composable
fun appStr(@StringRes id: Int, vararg formatArgs: Any): String {
    val res = LocalAppResources.current ?: LocalContext.current.resources
    return res.getString(id, *formatArgs)
}

val AnekFontFamily = FontFamily(
    Font(R.font.anek_latin, FontWeight.Normal),
    Font(R.font.anek_latin, FontWeight.Medium),
    Font(R.font.anek_latin, FontWeight.SemiBold),
    Font(R.font.anek_latin, FontWeight.Bold),
    Font(R.font.anek_latin, FontWeight.ExtraBold)
)

val MonoCodeFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

object PayStripSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

object PayStripTypography {
    val AmountHero = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    )
    val AmountLarge = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum"
    )
    val PageTitle = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp
    )
    val SectionTitle = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    )
    val Body = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    )
    val BodyBold = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    )
    val Caption = TextStyle(
        fontFamily = AnekFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    )
    val Code = TextStyle(
        fontFamily = MonoCodeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.6.sp
    )
}

private val LightMaterialScheme = lightColorScheme(
    primary = LightPayStripColors.primary,
    onPrimary = LightPayStripColors.onPrimary,
    background = LightPayStripColors.background,
    onBackground = LightPayStripColors.ink,
    surface = LightPayStripColors.card,
    onSurface = LightPayStripColors.ink,
    surfaceVariant = LightPayStripColors.background,
    onSurfaceVariant = LightPayStripColors.muted,
    outline = LightPayStripColors.line,
    error = LightPayStripColors.red
)

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkPayStripColors.primary,
    onPrimary = DarkPayStripColors.onPrimary,
    background = DarkPayStripColors.background,
    onBackground = DarkPayStripColors.ink,
    surface = DarkPayStripColors.card,
    onSurface = DarkPayStripColors.ink,
    surfaceVariant = DarkPayStripColors.background,
    onSurfaceVariant = DarkPayStripColors.muted,
    outline = DarkPayStripColors.line,
    error = DarkPayStripColors.red
)

private val AppTypography = Typography(
    headlineLarge = PayStripTypography.AmountHero,
    headlineSmall = PayStripTypography.PageTitle,
    titleMedium = PayStripTypography.SectionTitle,
    bodyLarge = PayStripTypography.Body,
    bodyMedium = PayStripTypography.Body,
    bodySmall = PayStripTypography.Caption
)

@Composable
fun PayStripTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotionOverride: Boolean = false,
    appResources: Resources? = null,
    languageCode: String = "en",
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkPayStripColors else LightPayStripColors
    val scheme = if (darkTheme) DarkMaterialScheme else LightMaterialScheme
    val context = LocalContext.current
    val animScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    val reducedMotion = animScale == 0f || reducedMotionOverride

    CompositionLocalProvider(
        LocalPayStripColors provides colors,
        LocalReducedMotion provides reducedMotion,
        LocalAppResources provides appResources,
        LocalLanguageCode provides languageCode
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            content = content
        )
    }
}
