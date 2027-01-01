package com.cloudtodo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cloudtodo.util.RecurrenceHelper
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * Combined Date + Time picker dialog with top "日期" / "时间" tabs,
 * matching Microsoft To Do's direct-switch calendar & time picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerDialog(
    initialDate: LocalDate = LocalDate.now(),
    initialTime: LocalTime? = null,
    initialTab: Int = 0, // 0 = 日期, 1 = 时间
    startOfWeek: String = "system",
    accent: Color = AppColors.AccentBlue,
    onDismiss: () -> Unit,
    onConfirm: (date: LocalDate, time: LocalTime?) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var viewMonth by remember { mutableStateOf(YearMonth.from(initialDate)) }
    var timeEnabled by remember { mutableStateOf(initialTime != null || initialTab == 1) }

    val initTime = initialTime ?: LocalTime.of(9, 0)
    val timePickerState = rememberTimePickerState(
        initialHour = initTime.hour,
        initialMinute = initTime.minute,
        is24Hour = true
    )

    val orderedDays = remember(startOfWeek) { RecurrenceHelper.orderedDaysOfWeek(startOfWeek) }
    val firstDow = orderedDays.first()
    val today = remember { LocalDate.now() }

    val formattedTime = String.format("%02d:%02d", timePickerState.hour, timePickerState.minute)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Dialog,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Tabs: 日期 | 时间
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = AppColors.SurfaceElevated,
                    contentColor = AppColors.TextPrimary,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = accent,
                            height = 2.5.dp
                        )
                    },
                    divider = {}
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Text(
                                "日期",
                                fontSize = 14.sp,
                                fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selectedTab == 0) AppColors.TextPrimary else AppColors.TextSecondary
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            timeEnabled = true
                        },
                        text = {
                            Text(
                                if (timeEnabled) "时间 ($formattedTime)" else "时间",
                                fontSize = 14.sp,
                                fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selectedTab == 1) AppColors.TextPrimary else AppColors.TextSecondary
                            )
                        }
                    )
                }

                // Header summary (year + date + optional time)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Surface)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        "${selectedDate.year}年",
                        fontSize = 13.sp,
                        color = AppColors.TextSecondary
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日${RecurrenceHelper.shortWeekday(selectedDate.dayOfWeek.value)}",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.TextPrimary
                        )
                        if (timeEnabled) {
                            Text(
                                formattedTime,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }
                }

                HorizontalDivider(color = AppColors.Divider)

                if (selectedTab == 0) {
                    // Date Calendar Tab
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        // Month switcher
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { viewMonth = viewMonth.minusMonths(1) }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = "上个月",
                                    tint = AppColors.TextPrimary
                                )
                            }
                            Text(
                                "${viewMonth.year}年${viewMonth.monthValue}月",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextPrimary
                            )
                            IconButton(onClick = { viewMonth = viewMonth.plusMonths(1) }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "下个月",
                                    tint = AppColors.TextPrimary
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        // Weekday headers
                        Row(modifier = Modifier.fillMaxWidth()) {
                            orderedDays.forEach { dow ->
                                Text(
                                    text = RecurrenceHelper.shortSingleWeekday(dow),
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    fontSize = 12.sp,
                                    color = AppColors.TextMuted
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Calendar day cells
                        val firstOfMonth = viewMonth.atDay(1)
                        val startOffset = (firstOfMonth.dayOfWeek.value - firstDow.value + 7) % 7
                        val daysInMonth = viewMonth.lengthOfMonth()
                        val totalSlots = ((startOffset + daysInMonth + 6) / 7) * 7
                        val rows = totalSlots / 7

                        for (r in 0 until rows) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                for (c in 0 until 7) {
                                    val idx = r * 7 + c
                                    val dayNum = idx - startOffset + 1
                                    if (dayNum < 1 || dayNum > daysInMonth) {
                                        Box(modifier = Modifier.weight(1f).height(38.dp))
                                    } else {
                                        val date = viewMonth.atDay(dayNum)
                                        val isSelected = date == selectedDate
                                        val isToday = date == today
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            isSelected -> accent
                                                            isToday -> accent.copy(alpha = 0.16f)
                                                            else -> Color.Transparent
                                                        }
                                                    )
                                                    .clickable { selectedDate = date },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                    color = when {
                                                        isSelected -> Color.White
                                                        isToday -> accent
                                                        else -> AppColors.TextPrimary
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Time Picker Tab
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TimePicker(
                            state = timePickerState,
                            colors = TimePickerDefaults.colors(
                                clockDialColor = AppColors.SurfaceElevated,
                                selectorColor = accent,
                                containerColor = AppColors.Dialog,
                                clockDialSelectedContentColor = Color.White,
                                clockDialUnselectedContentColor = AppColors.TextPrimary,
                                timeSelectorSelectedContainerColor = accent.copy(alpha = 0.2f),
                                timeSelectorUnselectedContainerColor = AppColors.SurfaceElevated,
                                timeSelectorSelectedContentColor = accent,
                                timeSelectorUnselectedContentColor = AppColors.TextPrimary
                            )
                        )
                        if (timeEnabled) {
                            TextButton(onClick = {
                                timeEnabled = false
                                selectedTab = 0
                            }) {
                                Text("清除时间（仅保留日期）", color = AppColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Footer buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = AppColors.TextSecondary, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = {
                        val pickedTime = if (timeEnabled) {
                            LocalTime.of(timePickerState.hour, timePickerState.minute)
                        } else {
                            null
                        }
                        onConfirm(selectedDate, pickedTime)
                    }) {
                        Text("保存", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
