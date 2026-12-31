package com.cloudtodo.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

data class TodoThemePreset(
    val key: String,
    val label: String,
    val primaryColor: Color,
    val brush: Brush
)

object CloudThemes {
    val presets = listOf(
        TodoThemePreset(
            key = "theme-aurora",
            label = "极光蓝",
            primaryColor = Color(0xFF3B5BDB),
            brush = Brush.linearGradient(listOf(Color(0xFF3B5BDB), Color(0xFF5C7CFA), Color(0xFF74C0FC)))
        ),
        TodoThemePreset(
            key = "theme-sunset",
            label = "暮光紫",
            primaryColor = Color(0xFF9C36B5),
            brush = Brush.linearGradient(listOf(Color(0xFF5F3DC4), Color(0xFF9C36B5), Color(0xFFF783AC)))
        ),
        TodoThemePreset(
            key = "theme-forest",
            label = "森野绿",
            primaryColor = Color(0xFF2F9E6F),
            brush = Brush.linearGradient(listOf(Color(0xFF1B5E4A), Color(0xFF2F9E6F), Color(0xFF8CE99A)))
        ),
        TodoThemePreset(
            key = "theme-amber",
            label = "琥珀橙",
            primaryColor = Color(0xFFF08C00),
            brush = Brush.linearGradient(listOf(Color(0xFFC94B2B), Color(0xFFF08C00), Color(0xFFFFD43B)))
        ),
        TodoThemePreset(
            key = "theme-rose",
            label = "玫瑰粉",
            primaryColor = Color(0xFFE64980),
            brush = Brush.linearGradient(listOf(Color(0xFFA61E4D), Color(0xFFE64980), Color(0xFFFFA8A8)))
        ),
        TodoThemePreset(
            key = "theme-graphite",
            label = "石墨灰",
            primaryColor = Color(0xFF334155),
            brush = Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF334155), Color(0xFF475569)))
        )
    )

    fun byKey(key: String?): TodoThemePreset = presets.find { it.key == key } ?: presets.first()

    val recurrenceLabels = mapOf(
        "none" to "不重复",
        "daily" to "每天",
        "weekdays" to "工作日",
        "weekly" to "每周",
        "monthly" to "每月"
    )
}
