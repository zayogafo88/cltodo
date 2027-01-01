package com.cloudtodo.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Immutable
data class CloudColorPalette(
    val isDark: Boolean,
    val background: Color,       // Main screen canvas (Home / Detail)
    val listCanvas: Color,       // Slightly tinted canvas for card-based screens (ListDetail / TaskDetail / Settings)
    val surface: Color,          // Task rows & grouped cards
    val surfaceElevated: Color,  // Quick-add bar & bottom sheets
    val dialog: Color,           // Dialogs & overflow menus
    val divider: Color,          // Hairline subtle separators
    val cardBorder: Color,       // Subtle card border in light mode
    val ruleLine: Color,         // Notebook ruled lines behind empty list space
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val onAccent: Color,         // Text/icon color on top of accent button/circle
    val errorBg: Color,
    val accentBlue: Color,
    val accentRose: Color,
    val accentTeal: Color,
    val accentGreen: Color,
    val accentPurple: Color,
    val accentCoral: Color,
    val accentSlate: Color,
    val danger: Color
)

val DarkCloudPalette = CloudColorPalette(
    isDark = true,
    background = Color(0xFF000000),
    listCanvas = Color(0xFF000000),
    surface = Color(0xFF141416),
    surfaceElevated = Color(0xFF1E1E20),
    dialog = Color(0xFF252526),
    divider = Color(0xFF242426),
    cardBorder = Color(0xFF1F1F22),
    ruleLine = Color(0xFF121214),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF9CA3AF),
    textMuted = Color(0xFF6B7280),
    onAccent = Color(0xFF000000),
    errorBg = Color(0xFF2B1416),
    accentBlue = Color(0xFF7B92E8),
    accentRose = Color(0xFFE38896),
    accentTeal = Color(0xFF56B2A8),
    accentGreen = Color(0xFF4CAF7D),
    accentPurple = Color(0xFFB388EB),
    accentCoral = Color(0xFFE07A6B),
    accentSlate = Color(0xFF8E9AAF),
    danger = Color(0xFFEF5350)
)

val LightCloudPalette = CloudColorPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    listCanvas = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    dialog = Color(0xFFFFFFFF),
    divider = Color(0xFFE5E7EB),
    cardBorder = Color(0xFFE8ECF2),
    ruleLine = Color(0xFFE8ECF3),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
    textMuted = Color(0xFF9CA3AF),
    onAccent = Color(0xFFFFFFFF),
    errorBg = Color(0xFFFEF2F2),
    accentBlue = Color(0xFF4664D6),
    accentRose = Color(0xFFC74B63),
    accentTeal = Color(0xFF1F877D),
    accentGreen = Color(0xFF2B8A56),
    accentPurple = Color(0xFF7E52C9),
    accentCoral = Color(0xFFC85645),
    accentSlate = Color(0xFF5A687D),
    danger = Color(0xFFDC2626)
)

val LocalCloudColors = staticCompositionLocalOf { DarkCloudPalette }

/**
 * Dynamic light/dark palette accessor matching Microsoft To Do Android.
 * Automatically adapts when system theme or user preference switches.
 */
object AppColors {
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = LocalCloudColors.current.isDark
    val Background: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.background
    val ListCanvas: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.listCanvas
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.surface
    val SurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.surfaceElevated
    val Dialog: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.dialog
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.divider
    val CardBorder: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.cardBorder
    val RuleLine: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.ruleLine
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.textMuted
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.onAccent
    val ErrorBg: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.errorBg

    val AccentBlue: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentBlue
    val AccentRose: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentRose
    val AccentTeal: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentTeal
    val AccentGreen: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentGreen
    val AccentPurple: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentPurple
    val AccentCoral: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentCoral
    val AccentSlate: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.accentSlate
    val Danger: Color @Composable @ReadOnlyComposable get() = LocalCloudColors.current.danger
}

data class TodoThemePreset(
    val key: String,
    val label: String,
    val darkAccent: Color,
    val lightAccent: Color
) {
    val primaryColor: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalCloudColors.current.isDark) darkAccent else lightAccent

    val brush: Brush
        @Composable @ReadOnlyComposable
        get() = if (LocalCloudColors.current.isDark) {
            Brush.verticalGradient(listOf(Color(0xFF000000), darkAccent.copy(alpha = 0.08f)))
        } else {
            Brush.verticalGradient(listOf(lightAccent.copy(alpha = 0.07f), Color(0xFFF4F6FA)))
        }
}

object CloudThemes {
    val presets = listOf(
        TodoThemePreset("theme-aurora", "靛蓝", Color(0xFF7B92E8), Color(0xFF4664D6)),
        TodoThemePreset("theme-sunset", "丁香紫", Color(0xFFB388EB), Color(0xFF7E52C9)),
        TodoThemePreset("theme-rose", "玫瑰粉", Color(0xFFE38896), Color(0xFFC74B63)),
        TodoThemePreset("theme-amber", "珊瑚橙", Color(0xFFE07A6B), Color(0xFFC85645)),
        TodoThemePreset("theme-forest", "森绿", Color(0xFF58B07B), Color(0xFF2B8A56)),
        TodoThemePreset("theme-teal", "青岚", Color(0xFF56B2A8), Color(0xFF1F877D)),
        TodoThemePreset("theme-graphite", "雾灰", Color(0xFF8E9AAF), Color(0xFF5A687D))
    )

    fun byKey(key: String?): TodoThemePreset = presets.find { it.key == key } ?: presets.first()

    val recurrenceLabels = mapOf(
        "none" to "不重复",
        "daily" to "每 1 天",
        "weekdays" to "工作日",
        "weekly" to "每 1 周",
        "monthly" to "每 1 个月",
        "yearly" to "每 1 年"
    )
}
