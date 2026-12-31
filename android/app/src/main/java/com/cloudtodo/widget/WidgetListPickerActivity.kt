package com.cloudtodo.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.data.LocalDatabase
import com.cloudtodo.data.ServerPrefs
import com.cloudtodo.ui.AppColors
import com.cloudtodo.ui.CloudThemes
import com.cloudtodo.ui.DarkCloudPalette
import com.cloudtodo.ui.LightCloudPalette
import com.cloudtodo.ui.LocalCloudColors
import kotlinx.coroutines.launch

/**
 * Translucent bottom-sheet Activity floating directly over the Android home screen wallpaper,
 * matching Microsoft To Do's desktop widget list switcher.
 */
class WidgetListPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val currentScopeHint = intent?.getStringExtra(EXTRA_CURRENT_SCOPE)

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
                    WidgetListPickerSheet(
                        appWidgetId = appWidgetId,
                        initialScope = currentScopeHint,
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
        const val EXTRA_CURRENT_SCOPE = "current_scope"
    }
}

@Composable
private fun WidgetListPickerSheet(
    appWidgetId: Int,
    initialScope: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { LocalDatabase.get(context) }
    val prefs = remember { ServerPrefs(context) }

    val lists by db.listDao().observeLists().collectAsState(initial = emptyList())
    val savedGlobalScope by prefs.widgetScope.collectAsState(initial = initialScope ?: "myday")
    val activeScope = initialScope ?: savedGlobalScope

    val defaultList = remember(lists) { lists.find { it.isDefault } }
    val customLists = remember(lists) { lists.filter { !it.isDefault } }

    fun selectScope(chosenScope: String) {
        scope.launch {
            MyDayWidget.setScope(
                context = context,
                scopeKey = chosenScope,
                appWidgetId = appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            )
            onDismiss()
        }
    }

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
            color = AppColors.Dialog,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = 10.dp)
            ) {
                item {
                    PickerRow(
                        icon = Icons.Outlined.WbSunny,
                        iconTint = if (AppColors.IsDark) Color(0xFFD1D5DB) else Color(0xFF4B5563),
                        title = "我的一天",
                        selected = activeScope == "myday",
                        onClick = { selectScope("myday") }
                    )
                }
                item {
                    PickerRow(
                        icon = Icons.Outlined.StarOutline,
                        iconTint = AppColors.AccentRose,
                        title = "重要",
                        selected = activeScope == "important",
                        onClick = { selectScope("important") }
                    )
                }
                item {
                    PickerRow(
                        icon = Icons.Outlined.CalendarMonth,
                        iconTint = AppColors.AccentTeal,
                        title = "计划内",
                        selected = activeScope == "planned",
                        onClick = { selectScope("planned") }
                    )
                }
                defaultList?.let { def ->
                    item(key = "def_${def.id}") {
                        PickerRow(
                            icon = Icons.Outlined.Home,
                            iconTint = AppColors.AccentGreen,
                            title = def.name,
                            selected = activeScope == "list:${def.id}",
                            onClick = { selectScope("list:${def.id}") }
                        )
                    }
                }

                if (customLists.isNotEmpty()) {
                    item {
                        HorizontalDivider(
                            color = AppColors.Divider,
                            thickness = 1.dp,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                    items(customLists, key = { it.id }) { list ->
                        val accent = CloudThemes.byKey(list.themeGradient).primaryColor
                        val isSelected = activeScope == "list:${list.id}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectScope("list:${list.id}") }
                                .padding(horizontal = 20.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (list.icon.isBlank() || list.icon == "📋") {
                                Icon(
                                    Icons.AutoMirrored.Outlined.List,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Text(list.icon, fontSize = 18.sp)
                            }
                            Spacer(Modifier.size(18.dp))
                            Text(
                                text = list.name,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) AppColors.AccentBlue else AppColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "已选中",
                                    tint = AppColors.AccentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(18.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) AppColors.AccentBlue else AppColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = "已选中",
                tint = AppColors.AccentBlue,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
