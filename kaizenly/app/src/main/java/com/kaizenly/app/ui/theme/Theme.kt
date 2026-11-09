@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.kaizenly.app.ui.theme

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kaizenly.app.R

/**
 * Neutrals are Kaizenly's own (2026-11-10): the same faint tint BlockIt used,
 * but green instead of brown/orange — green is the max channel, same lightness
 * and same tint strength, so the tint stays barely noticeable. The accent family
 * is Kaizenly's own yellow-green (2026-11-09): sampled from a reference
 * screenshot — pale green #CBE8C3, action green #27F24C (user-picked, 2026-11-09)
 * / deep #1DBF3A, dark green #1C2D28 — replacing blockit's orange so the app no
 * longer looks like the target app. The first green revision (#589E47 / #3C732E)
 * was too dull next to orange's punch; #27F24C restores the bright,
 * attention-grabbing peak.
 */
@Immutable
data class KaizenColors(
    val dark: Boolean,
    val background: Color,
    val surfaceBright: Color,
    val surfaceVariant: Color,
    val sheet: Color,
    val accent: Color,
    val accentDeep: Color,
    val cream: Color,
    val creamVariant: Color,
    val peach: Color,
    val onPeach: Color,
    val selectedPill: Color,
    val onSelectedPill: Color,
    val outline: Color,
    val muted: Color,
    val presetSelected: Color,
    val presetSelectedText: Color,
    val navBackground: Color,
    val danger: Color,
)

/** `colorOnPrimaryContainer` (#1C2D28) — text/icon on an accent-filled pill or card. */
val OnAccent = Color(0xFF1C2D28)

// a9.a path interpolators from blockit.
val EaseA = CubicBezierEasing(0.2f, 0f, 0f, 1f)
val EaseFast = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
val EaseIn = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
val Overshoot25 = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
val Overshoot30 = CubicBezierEasing(0.30f, 1.72f, 0.56f, 1f)

private val Dark = KaizenColors(
    dark = true,
    background = Color(0xFF1D201A),
    surfaceBright = Color(0xFF2A3327),
    surfaceVariant = Color(0xFF232720),
    sheet = Color(0xFF2A2E26),
    accent = Color(0xFF27F24C),
    accentDeep = Color(0xFF1DBF3A),
    cream = Color(0xFFECFBE1),
    creamVariant = Color(0xFFE4FAD3),
    peach = Color(0xFFCBE8C3),
    onPeach = Color(0xFF1C2D28),
    selectedPill = Color(0xFFCBE8C3),
    onSelectedPill = Color(0xFF1C2D28),
    outline = Color(0xFF7A807A),
    muted = Color(0xFF909C8A),
    presetSelected = Color(0xFFA9B4A0),
    presetSelectedText = Color(0xFF333B2E),
    navBackground = Color(0xFF272E24),
    danger = Color(0xFFFF6B57),
)

private val Light = KaizenColors(
    dark = false,
    background = Color(0xFFE0E0E0),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFDBDBDB),
    sheet = Color(0xFFE0E0E0),
    accent = Color(0xFF1DBF3A),
    accentDeep = Color(0xFF17992F),
    cream = Color(0xFF2A2C29),
    creamVariant = Color(0xFF717870),
    peach = Color(0xFF5B615A),
    onPeach = Color(0xFFEFF4EE),
    selectedPill = Color(0xFFCBE8C3),
    onSelectedPill = Color(0xFF1C2D28),
    outline = Color(0xFF5B615A),
    muted = Color(0xFF717870),
    presetSelected = Color(0xFF5B615A),
    presetSelectedText = Color(0xFFEFF4EE),
    navBackground = Color(0xFFFFFFFF),
    danger = Color(0xFFB3261E),
)

val LocalKaizenColors = staticCompositionLocalOf { Dark }

val LocalKaizenHaptics = staticCompositionLocalOf { true }

val KaizenColors.isDark: Boolean get() = dark

@Suppress("unused")
val LocalKaizenIsDark = staticCompositionLocalOf { true }

private fun colorsFor(dark: Boolean): KaizenColors = if (dark) Dark else Light

@Composable
fun KaizenlyTheme(themeMode: Int = 2, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    val c = colorsFor(dark)
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = c.cream,
            primaryContainer = c.surfaceBright,
            onPrimaryContainer = c.cream,
            secondary = c.peach,
            onSecondary = c.onPeach,
            secondaryContainer = c.selectedPill,
            onSecondaryContainer = c.onSelectedPill,
            background = c.background,
            onBackground = c.cream,
            surface = c.surfaceBright,
            onSurface = c.cream,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.creamVariant,
            outline = c.outline,
            error = c.danger,
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = c.creamVariant,
            primaryContainer = c.surfaceBright,
            onPrimaryContainer = c.cream,
            secondary = c.peach,
            onSecondary = c.onPeach,
            secondaryContainer = c.creamVariant,
            onSecondaryContainer = c.surfaceBright,
            background = c.background,
            onBackground = c.cream,
            surface = c.surfaceBright,
            onSurface = c.cream,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.muted,
            outline = c.outline,
            error = c.danger,
        )
    }
    CompositionLocalProvider(LocalKaizenColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = KaizenTypography, content = content)
    }
}

// ------------------------------------------------------------------ type

private fun dm(weight: Int) = Font(
    resId = R.font.dm_sans,
    weight = FontWeight(weight),
    variationSettings = if (Build.VERSION.SDK_INT >= 26) {
        FontVariation.Settings(FontVariation.weight(weight))
    } else {
        FontVariation.Settings()
    },
)

val KaizenFont = FontFamily(
    dm(300),
    dm(400),
    dm(500),
    dm(600),
    dm(700),
)

private val base = TextStyle(fontFamily = KaizenFont, color = Color.Unspecified)

val KaizenTypography = Typography(
    displayLarge = base.copy(fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
    displayMedium = base.copy(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
    displaySmall = base.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
    headlineLarge = base.copy(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.015).em),
    headlineMedium = base.copy(fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em),
    headlineSmall = base.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium),
    titleLarge = base.copy(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = base.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = base.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
    bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.copy(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.02.em),
    labelSmall = base.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.14.em),
)

object Kd {
    val cornerLarge = 24
    val cornerSmall = 12
    val gap = 6
    val margin = 12
}
