package com.cloudtodo.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

data class TodoThemePreset(
    val key: String,
    val label: String,
    val primaryColor: Color,
    val brush: Brush
)

/**
 * Authentic Microsoft To Do Android dark-mode palette matching the user's reference screenshots.
 */
object AppColors {
    val Background = Color(0xFF000000)      // True OLED black canvas
    val Surface = Color(0xFF141416)         // Task cards & grouped setting rows
    val SurfaceElevated = Color(0xFF1E1E20) // Quick-add bar & bottom sheets
    val Dialog = Color(0xFF252526)          // Dialogs & overflow menus
    val Divider = Color(0xFF242426)         // Hairline subtle separators
    val RuleLine = Color(0xFF121214)        // Notebook ruled lines behind empty list space
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextMuted = Color(0xFF6B7280)

    // Muted Microsoft To Do Fluent accents (dark mode calibrated)
    val AccentBlue = Color(0xFF7B92E8)
    val AccentRose = Color(0xFFE38896)
    val AccentTeal = Color(0xFF56B2A8)
    val AccentGreen = Color(0xFF4CAF7D)
    val AccentPurple = Color(0xFFB388EB)
    val AccentCoral = Color(0xFFE07A6B)
    val AccentSlate = Color(0xFF8E9AAF)
    val Danger = Color(0xFFEF5350)
}

object CloudThemes {
    val presets = listOf(
        TodoThemePreset(
            key = "theme-aurora",
            label = "靛蓝",
            primaryColor = Color(0xFF7B92E8),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF0A0D18)))
        ),
        TodoThemePreset(
            key = "theme-sunset",
            label = "丁香紫",
            primaryColor = Color(0xFFB388EB),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF110A1A)))
        ),
        TodoThemePreset(
            key = "theme-rose",
            label = "玫瑰粉",
            primaryColor = Color(0xFFE38896),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF180A0E)))
        ),
        TodoThemePreset(
            key = "theme-amber",
            label = "珊瑚橙",
            primaryColor = Color(0xFFE07A6B),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF180C09)))
        ),
        TodoThemePreset(
            key = "theme-forest",
            label = "森绿",
            primaryColor = Color(0xFF58B07B),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF09140E)))
        ),
        TodoThemePreset(
            key = "theme-teal",
            label = "青岚",
            primaryColor = Color(0xFF56B2A8),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF081413)))
        ),
        TodoThemePreset(
            key = "theme-graphite",
            label = "雾灰",
            primaryColor = Color(0xFF8E9AAF),
            brush = Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF111317)))
        )
    )

    fun byKey(key: String?): TodoThemePreset = presets.find { it.key == key } ?: presets.first()

    val recurrenceLabels = mapOf(
        "none" to "不重复",
        "daily" to "每 1 天",
        "weekdays" to "工作日",
        "weekly" to "每 1 周",
        "monthly" to "每 1 个月"
    )
}
