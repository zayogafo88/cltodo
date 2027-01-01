package com.cloudtodo.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cloudtodo.util.RecurrenceHelper
import java.time.LocalDate

/**
 * Custom recurrence dialog ("重复周期...") matching Microsoft To Do:
 * - Positive integer interval
 * - Unit dropdown: 天 / 周 / 月 / 年
 * - Multi-select circular weekday chips when unit == "weeks", ordered by startOfWeek
 */
@Composable
fun CustomRecurrenceDialog(
    initialRule: String,
    baseDate: LocalDate = LocalDate.now(),
    startOfWeek: String = "system",
    accent: Color = AppColors.AccentBlue,
    onDismiss: () -> Unit,
    onConfirm: (rule: String) -> Unit
) {
    val parsed = remember(initialRule) { RecurrenceHelper.parseCustom(initialRule) }
    val initUnit = remember(initialRule) {
        when {
            parsed != null -> parsed.unit
            initialRule == "daily" -> "days"
            initialRule == "monthly" -> "months"
            initialRule == "yearly" -> "years"
            else -> "weeks"
        }
    }
    var intervalText by remember { mutableStateOf((parsed?.interval ?: 1).toString()) }
    var unit by remember { mutableStateOf(initUnit) }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var selectedDays by remember {
        mutableStateOf(
            if (parsed != null && parsed.unit == "weeks" && parsed.days.isNotEmpty()) {
                parsed.days.toSet()
            } else {
                setOf(baseDate.dayOfWeek.value)
            }
        )
    }

    val unitOptions = listOf(
        "days" to "天",
        "weeks" to "周",
        "months" to "月",
        "years" to "年"
    )
    val orderedDays = remember(startOfWeek) { RecurrenceHelper.orderedDaysOfWeek(startOfWeek) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Dialog,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp)
            ) {
                Text(
                    "重复周期...",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = intervalText,
                        onValueChange = { v ->
                            intervalText = v.filter { it.isDigit() }.take(3)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = AppColors.TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = AppColors.Divider,
                            cursorColor = accent
                        ),
                        modifier = Modifier.width(76.dp)
                    )

                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AppColors.SurfaceElevated,
                            modifier = Modifier.clickable { unitMenuExpanded = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    unitOptions.firstOrNull { it.first == unit }?.second ?: "周",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = AppColors.TextPrimary
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Outlined.ArrowDropDown,
                                    contentDescription = null,
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = unitMenuExpanded,
                            onDismissRequest = { unitMenuExpanded = false },
                            modifier = Modifier.background(AppColors.Dialog)
                        ) {
                            unitOptions.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = AppColors.TextPrimary, fontSize = 15.sp) },
                                    onClick = {
                                        unit = key
                                        unitMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (unit == "weeks") {
                    Spacer(Modifier.height(18.dp))
                    // Two rows: 4 chips + 3 chips (matching Screenshot 6)
                    val firstRow = orderedDays.take(4)
                    val secondRow = orderedDays.drop(4)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(firstRow, secondRow).forEach { rowDays ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowDays.forEach { dow ->
                                    val iso = dow.value
                                    val active = iso in selectedDays
                                    Surface(
                                        shape = CircleShape,
                                        color = if (active) accent else Color.Transparent,
                                        border = if (active) null else BorderStroke(1.dp, AppColors.TextMuted),
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                selectedDays = if (active) {
                                                    if (selectedDays.size > 1) selectedDays - iso else selectedDays
                                                } else {
                                                    selectedDays + iso
                                                }
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = RecurrenceHelper.shortWeekday(iso),
                                                fontSize = 12.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                color = if (active) Color.White else AppColors.TextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = AppColors.TextSecondary, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = {
                        val interval = (intervalText.toIntOrNull() ?: 1).coerceIn(1, 999)
                        val rule = RecurrenceHelper.buildCustomRule(
                            interval = interval,
                            unit = unit,
                            days = if (unit == "weeks") selectedDays.toList() else emptyList()
                        )
                        onConfirm(rule)
                    }) {
                        Text("完成", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
