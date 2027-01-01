package com.cloudtodo.util

import com.cloudtodo.data.TaskEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

data class ParsedCustomRecurrence(
    val interval: Int,
    /** "days" | "weeks" | "months" | "years" */
    val unit: String,
    /** ISO weekdays 1=Mon .. 7=Sun */
    val days: List<Int>
)

object RecurrenceHelper {
    private val customRuleRegex = Regex("""^custom:(\d{1,3}):(days|weeks|months|years)(?::([1-7](?:,[1-7])*))?$""")

    val startOfWeekOptions: List<Pair<String, String>> = listOf(
        "system" to "系统默认",
        "sunday" to "周日",
        "monday" to "周一",
        "tuesday" to "星期二",
        "wednesday" to "星期三",
        "thursday" to "星期四",
        "friday" to "星期五",
        "saturday" to "周六"
    )

    fun startOfWeekLabel(mode: String): String =
        startOfWeekOptions.firstOrNull { it.first == mode }?.second ?: "系统默认"

    fun resolveStartOfWeek(mode: String): DayOfWeek = when (mode) {
        "sunday" -> DayOfWeek.SUNDAY
        "monday" -> DayOfWeek.MONDAY
        "tuesday" -> DayOfWeek.TUESDAY
        "wednesday" -> DayOfWeek.WEDNESDAY
        "thursday" -> DayOfWeek.THURSDAY
        "friday" -> DayOfWeek.FRIDAY
        "saturday" -> DayOfWeek.SATURDAY
        else -> runCatching { WeekFields.of(Locale.getDefault()).firstDayOfWeek }.getOrDefault(DayOfWeek.MONDAY)
    }

    fun orderedDaysOfWeek(startOfWeek: String): List<DayOfWeek> {
        val first = resolveStartOfWeek(startOfWeek)
        val firstVal = first.value // 1=Mon .. 7=Sun
        return (0..6).map { offset -> DayOfWeek.of(((firstVal - 1 + offset) % 7) + 1) }
    }

    fun shortSingleWeekday(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "一"
        DayOfWeek.TUESDAY -> "二"
        DayOfWeek.WEDNESDAY -> "三"
        DayOfWeek.THURSDAY -> "四"
        DayOfWeek.FRIDAY -> "五"
        DayOfWeek.SATURDAY -> "六"
        DayOfWeek.SUNDAY -> "日"
    }

    fun shortWeekday(isoDay: Int): String = when (isoDay) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> ""
    }

    fun fullWeekday(isoDay: Int): String = when (isoDay) {
        1 -> "星期一"
        2 -> "星期二"
        3 -> "星期三"
        4 -> "星期四"
        5 -> "星期五"
        6 -> "星期六"
        7 -> "星期日"
        else -> ""
    }

    fun parseCustom(rule: String): ParsedCustomRecurrence? {
        val match = customRuleRegex.matchEntire(rule.trim()) ?: return null
        val interval = match.groupValues[1].toIntOrNull()?.coerceIn(1, 999) ?: 1
        val unit = match.groupValues[2]
        val daysRaw = match.groupValues[3]
        val days = if (unit == "weeks" && daysRaw.isNotBlank()) {
            daysRaw.split(",").mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }.distinct().sorted()
        } else {
            emptyList()
        }
        return ParsedCustomRecurrence(interval, unit, days)
    }

    fun buildCustomRule(interval: Int, unit: String, days: List<Int> = emptyList()): String {
        val clamped = interval.coerceIn(1, 999)
        if (unit == "weeks") {
            val clean = days.filter { it in 1..7 }.distinct().sorted()
            if (clean.isNotEmpty()) return "custom:$clamped:weeks:${clean.joinToString(",")}"
        }
        return "custom:$clamped:$unit"
    }

    fun formatTitle(rule: String): String = when (rule) {
        "none", "" -> "不重复"
        "daily" -> "每 1 天"
        "weekdays" -> "工作日"
        "weekly" -> "每 1 周"
        "monthly" -> "每 1 个月"
        "yearly" -> "每 1 年"
        else -> {
            val parsed = parseCustom(rule)
            if (parsed == null) "不重复"
            else {
                val unitText = when (parsed.unit) {
                    "days" -> "天"
                    "weeks" -> "周"
                    "months" -> "个月"
                    "years" -> "年"
                    else -> ""
                }
                "每 ${parsed.interval} $unitText"
            }
        }
    }

    fun formatSubtitle(rule: String, startOfWeek: String = "system"): String? {
        val parsed = parseCustom(rule) ?: return null
        if (parsed.unit != "weeks" || parsed.days.isEmpty()) return null
        val firstIso = resolveStartOfWeek(startOfWeek).value
        val ordered = parsed.days.sortedBy { (it - firstIso + 7) % 7 }
        return ordered.joinToString(", ") { fullWeekday(it) }
    }

    fun formatCompact(rule: String, startOfWeek: String = "system"): String {
        if (rule == "none" || rule.isBlank()) return "重复"
        val parsed = parseCustom(rule)
        if (parsed != null && parsed.unit == "weeks" && parsed.days.isNotEmpty()) {
            val firstIso = resolveStartOfWeek(startOfWeek).value
            val ordered = parsed.days.sortedBy { (it - firstIso + 7) % 7 }
            return "每${parsed.interval}周 (${ordered.joinToString("、") { shortWeekday(it) }})"
        }
        return formatTitle(rule)
    }

    /**
     * Computes the next due date for a recurring task, matching backend/src/utils/recurrence.ts.
     */
    fun computeNextDueDate(currentDateStr: String?, rule: String): String? {
        if (rule == "none" || rule.isBlank()) return null

        val base = runCatching {
            if (!currentDateStr.isNullOrBlank()) LocalDate.parse(currentDateStr) else LocalDate.now()
        }.getOrElse { LocalDate.now() }

        val next = when (rule) {
            "daily" -> base.plusDays(1)
            "weekdays" -> {
                var candidate = base.plusDays(1)
                while (candidate.dayOfWeek == DayOfWeek.SATURDAY || candidate.dayOfWeek == DayOfWeek.SUNDAY) {
                    candidate = candidate.plusDays(1)
                }
                candidate
            }
            "weekly" -> base.plusWeeks(1)
            "monthly" -> base.plusMonths(1)
            "yearly" -> base.plusYears(1)
            else -> {
                val parsed = parseCustom(rule) ?: return null
                when (parsed.unit) {
                    "days" -> base.plusDays(parsed.interval.toLong())
                    "months" -> base.plusMonths(parsed.interval.toLong())
                    "years" -> base.plusYears(parsed.interval.toLong())
                    "weeks" -> {
                        if (parsed.days.isEmpty()) {
                            base.plusWeeks(parsed.interval.toLong())
                        } else {
                            val baseIso = base.dayOfWeek.value // 1=Mon .. 7=Sun
                            val laterInSameWeek = parsed.days.firstOrNull { it > baseIso }
                            if (laterInSameWeek != null) {
                                base.plusDays((laterInSameWeek - baseIso).toLong())
                            } else {
                                val monday = base.minusDays((baseIso - 1).toLong())
                                monday.plusWeeks(parsed.interval.toLong()).plusDays((parsed.days.first() - 1).toLong())
                            }
                        }
                    }
                    else -> return null
                }
            }
        }
        return next.toString()
    }

    /**
     * Only the latest occurrence in a recurring series may spawn the next occurrence.
     * Unchecking and re-completing an older occurrence must NOT generate duplicate tasks.
     */
    fun shouldSpawnNextRecurrence(
        task: TaskEntity,
        allTasks: List<TaskEntity>,
        nextDueDate: String?
    ): Boolean {
        if (nextDueDate.isNullOrBlank() || task.recurrenceRule == "none" || task.recurrenceRule.isBlank()) {
            return false
        }
        val hasLaterSibling = allTasks.any { other ->
            if (other.id == task.id) return@any false
            if (other.listId != task.listId) return@any false
            if (other.title != task.title) return@any false
            if (other.recurrenceRule != task.recurrenceRule) return@any false
            if (other.dueDate == nextDueDate) return@any true
            if (!task.dueDate.isNullOrBlank() && !other.dueDate.isNullOrBlank() && other.dueDate > task.dueDate) {
                return@any true
            }
            if (task.dueDate.isNullOrBlank() && !other.isCompleted && !other.dueDate.isNullOrBlank()) {
                return@any true
            }
            false
        }
        return !hasLaterSibling
    }
}
