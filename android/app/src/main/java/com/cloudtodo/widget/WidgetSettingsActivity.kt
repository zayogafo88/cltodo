package com.cloudtodo.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.ui.AppColors
import com.cloudtodo.ui.DarkCloudPalette
import com.cloudtodo.ui.LightCloudPalette
import com.cloudtodo.ui.LocalCloudColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Translucent home-screen bottom sheet matching Microsoft To Do's desktop widget settings panel:
 * - 不透明度 (0%..100% live slider)
 * - 字号 (紧凑 / 常规 / 大号)
 * - 显示已完成任务 (switch)
 * - 显示任务详细信息 (switch)
 */
class WidgetSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val initialOpacity = intent?.getIntExtra(EXTRA_OPACITY, 100) ?: 100
        val initialFontSize = intent?.getStringExtra(EXTRA_FONT_SIZE) ?: "normal"
        val initialShowCompleted = intent?.getBooleanExtra(EXTRA_SHOW_COMPLETED, false) ?: false
        val initialShowDetails = intent?.getBooleanExtra(EXTRA_SHOW_DETAILS, true) ?: true

        setContent {
            val prefs = remember { ServerPrefs(applicationContext) }
            val themeMode by prefs.themeMode.collectAsState(initial = "system")
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            val palette = if (useDark) DarkCloudPalette else LightCloudPalette

            CompositionLocalProvider(LocalCloudColors provides palette) {
                MaterialTheme(
                    colorScheme = if (useDark) {
                        darkColorScheme(
                            primary = palette.accentBlue,
                            surface = palette.surface,
                            background = palette.background
                        )
                    } else {
                        lightColorScheme(
                            primary = palette.accentBlue,
                            surface = palette.surface,
                            background = palette.background
                        )
                    }
                ) {
                    WidgetSettingsSheet(
                        appWidgetId = appWidgetId,
                        initialOpacity = initialOpacity,
                        initialFontSize = initialFontSize,
                        initialShowCompleted = initialShowCompleted,
                        initialShowDetails = initialShowDetails,
                        onDismiss = { finishWithoutAnim() }
                    )
                }
            }
        }
    }

    private fun finishWithoutAnim() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_OPACITY = "widget_opacity"
        const val EXTRA_FONT_SIZE = "widget_font_size"
        const val EXTRA_SHOW_COMPLETED = "widget_show_completed"
        const val EXTRA_SHOW_DETAILS = "widget_show_details"
    }
}

private val FONT_SIZE_OPTIONS = listOf(
    "compact" to "紧凑",
    "normal" to "常规",
    "large" to "大号"
)

@Composable
private fun WidgetSettingsSheet(
    appWidgetId: Int,
    initialOpacity: Int,
    initialFontSize: String,
    initialShowCompleted: Boolean,
    initialShowDetails: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val validWidgetId = appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }

    var opacity by remember { mutableIntStateOf(initialOpacity.coerceIn(0, 100)) }
    var fontSize by remember { mutableStateOf(initialFontSize) }
    var showCompleted by remember { mutableStateOf(initialShowCompleted) }
    var showDetails by remember { mutableStateOf(initialShowDetails) }
    var fontChoicesExpanded by remember { mutableStateOf(false) }

    // Always reconcile with live Glance state for this specific widget instance
    LaunchedEffect(appWidgetId) {
        if (validWidgetId != null) {
            runCatching {
                val manager = GlanceAppWidgetManager(context)
                val gid = manager.getGlanceIdBy(validWidgetId)
                val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, gid)
                state[MyDayWidget.WIDGET_OPACITY_KEY]?.let { opacity = it.coerceIn(0, 100) }
                state[MyDayWidget.WIDGET_FONT_SIZE_KEY]?.let { fontSize = it }
                state[MyDayWidget.WIDGET_SHOW_COMPLETED_KEY]?.let { showCompleted = it }
                state[MyDayWidget.WIDGET_SHOW_DETAILS_KEY]?.let { showDetails = it }
            }
        }
    }

    fun pushUpdate(
        nextOpacity: Int? = null,
        nextFontSize: String? = null,
        nextShowCompleted: Boolean? = null,
        nextShowDetails: Boolean? = null
    ) {
        scope.launch {
            MyDayWidget.updateConfig(
                context = context,
                appWidgetId = validWidgetId,
                opacityPct = nextOpacity,
                fontSize = nextFontSize,
                showCompleted = nextShowCompleted,
                showDetails = nextShowDetails
            )
        }
    }

    val fontLabel = FONT_SIZE_OPTIONS.find { it.first == fontSize }?.second ?: "常规"
    val sheetBg = if (AppColors.IsDark) Color(0xFF1F2126) else Color(0xFFFFFFFF)
    val accent = Color(0xFF2589F5)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = sheetBg,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Row 1: 不透明度 slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "不透明度",
                        fontSize = 16.sp,
                        color = AppColors.TextPrimary,
                        modifier = Modifier.width(76.dp)
                    )
                    Slider(
                        value = opacity.toFloat(),
                        onValueChange = { raw ->
                            val snapped = raw.roundToInt().coerceIn(0, 100)
                            if (snapped != opacity) opacity = snapped
                        },
                        onValueChangeFinished = {
                            pushUpdate(nextOpacity = opacity)
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = if (AppColors.IsDark) Color(0xFFE5E7EB) else accent,
                            activeTrackColor = if (AppColors.IsDark) Color(0xFFE5E7EB) else accent,
                            inactiveTrackColor = if (AppColors.IsDark) Color(0xFF4B4F58) else Color(0xFFD1D5DB)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${opacity}%",
                        fontSize = 15.sp,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.width(44.dp)
                    )
                }

                // Row 2: 字号
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { fontChoicesExpanded = !fontChoicesExpanded }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = "字号",
                        fontSize = 16.sp,
                        color = AppColors.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = fontLabel,
                        fontSize = 14.sp,
                        color = AppColors.TextSecondary
                    )
                    AnimatedVisibility(visible = fontChoicesExpanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FONT_SIZE_OPTIONS.forEach { (key, label) ->
                                val selected = key == fontSize
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) accent.copy(alpha = if (AppColors.IsDark) 0.25f else 0.14f)
                                            else if (AppColors.IsDark) Color(0xFF2B2E35) else Color(0xFFF3F4F6)
                                        )
                                        .clickable {
                                            fontSize = key
                                            fontChoicesExpanded = false
                                            pushUpdate(nextFontSize = key)
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) accent else AppColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Row 3: 显示已完成任务
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !showCompleted
                            showCompleted = next
                            pushUpdate(nextShowCompleted = next)
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "显示已完成任务",
                        fontSize = 16.sp,
                        color = AppColors.TextPrimary
                    )
                    Switch(
                        checked = showCompleted,
                        onCheckedChange = { next ->
                            showCompleted = next
                            pushUpdate(nextShowCompleted = next)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = accent,
                            checkedTrackColor = accent.copy(alpha = 0.4f),
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = if (AppColors.IsDark) Color(0xFFB4B8C2) else Color.White,
                            uncheckedTrackColor = if (AppColors.IsDark) Color(0xFF393D46) else Color(0xFFE5E7EB),
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }

                // Row 4: 显示任务详细信息
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !showDetails
                            showDetails = next
                            pushUpdate(nextShowDetails = next)
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "显示任务详细信息",
                        fontSize = 16.sp,
                        color = AppColors.TextPrimary
                    )
                    Switch(
                        checked = showDetails,
                        onCheckedChange = { next ->
                            showDetails = next
                            pushUpdate(nextShowDetails = next)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = accent,
                            checkedTrackColor = accent.copy(alpha = 0.4f),
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = if (AppColors.IsDark) Color(0xFFB4B8C2) else Color.White,
                            uncheckedTrackColor = if (AppColors.IsDark) Color(0xFF393D46) else Color(0xFFE5E7EB),
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }

                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
