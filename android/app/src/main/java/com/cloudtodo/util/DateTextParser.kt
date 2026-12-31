package com.cloudtodo.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class ParsedDateResult(
    val date: String? = null,
    val time: String? = null,
    val cleanedTitle: String
)

/**
 * Lightweight natural-language Chinese / numeric date & time detector for task titles.
 * Examples:
 * - "明天下午3点开会" -> date=tomorrow, time="15:00", cleanedTitle="开会"
 * - "今晚 19:30 健身" -> date=today, time="19:30", cleanedTitle="健身"
 * - "下周一交报告" -> date=next Monday, time=null, cleanedTitle="交报告"
 * - "5月12日 体检" -> date=YYYY-05-12, time=null, cleanedTitle="体检"
 */
object DateTextParser {
    private val weekdayMap = mapOf(
        '一' to DayOfWeek.MONDAY,
        '二' to DayOfWeek.TUESDAY,
        '三' to DayOfWeek.WEDNESDAY,
        '四' to DayOfWeek.THURSDAY,
        '五' to DayOfWeek.FRIDAY,
        '六' to DayOfWeek.SATURDAY,
        '日' to DayOfWeek.SUNDAY,
        '天' to DayOfWeek.SUNDAY
    )

    private val cnDigits = mapOf(
        '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9, '十' to 10
    )

    private fun parseHour(raw: String): Int? {
        raw.toIntOrNull()?.let { return it }
        return when (raw) {
            "十" -> 10
            "十一" -> 11
            "十二" -> 12
            "零", "〇" -> 0
            else -> if (raw.length == 1) cnDigits[raw[0]] else null
        }
    }

    private fun formatTime(hour: Int, minute: Int): String? {
        if (hour !in 0..23 || minute !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun parse(input: String, today: LocalDate = LocalDate.now()): ParsedDateResult {
        var working = input
        var foundDate: LocalDate? = null
        var foundTime: String? = null
        var inferredToday = false

        fun removeSpan(regex: Regex): MatchResult? {
            val match = regex.find(working) ?: return null
            working = working.removeRange(match.range)
            return match
        }

        // 1. Explicit date: YYYY-MM-DD or YYYY/MM/DD
        val fullDateRegex = Regex("""(?<!\d)(20\d{2})[-/](0?[1-9]|1[0-2])[-/](0?[1-9]|[12]\d|3[01])(?!\d)""")
        fullDateRegex.find(working)?.let { m ->
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val d = m.groupValues[3].toInt()
            foundDate = runCatching { LocalDate.of(y, mo, d) }.getOrNull()
            if (foundDate != null) working = working.removeRange(m.range)
        }

        // 2. Chinese month-day: 5月12日 / 5月12号
        if (foundDate == null) {
            val mdRegex = Regex("""(1[0-2]|0?[1-9])月(3[01]|[12]\d|0?[1-9])[日号]?""")
            mdRegex.find(working)?.let { m ->
                val mo = m.groupValues[1].toInt()
                val d = m.groupValues[2].toInt()
                val candidate = runCatching { LocalDate.of(today.year, mo, d) }.getOrNull()
                if (candidate != null) {
                    foundDate = if (candidate.isBefore(today)) candidate.plusYears(1) else candidate
                    working = working.removeRange(m.range)
                }
            }
        }

        // 3. Relative Chinese dates
        if (foundDate == null) {
            val nextWeekRegex = Regex("""下(?:周|星期|礼拜)([一二三四五六日天])""")
            nextWeekRegex.find(working)?.let { m ->
                val dow = weekdayMap[m.groupValues[1][0]]
                if (dow != null) {
                    val startOfNextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                    val offset = (dow.value - 1).toLong()
                    foundDate = startOfNextWeek.plusDays(offset)
                    working = working.removeRange(m.range)
                }
            }
        }

        if (foundDate == null) {
            val thisWeekRegex = Regex("""(?:这|本)(?:周|星期|礼拜)([一二三四五六日天])""")
            thisWeekRegex.find(working)?.let { m ->
                val dow = weekdayMap[m.groupValues[1][0]]
                if (dow != null) {
                    foundDate = today.with(TemporalAdjusters.nextOrSame(dow))
                    working = working.removeRange(m.range)
                }
            }
        }

        if (foundDate == null) {
            when {
                Regex("""大后天""").containsMatchIn(working) -> {
                    removeSpan(Regex("""大后天"""))
                    foundDate = today.plusDays(3)
                }
                Regex("""后天""").containsMatchIn(working) -> {
                    removeSpan(Regex("""后天"""))
                    foundDate = today.plusDays(2)
                }
                Regex("""明晚|明天晚上""").containsMatchIn(working) -> {
                    removeSpan(Regex("""明晚|明天晚上"""))
                    foundDate = today.plusDays(1)
                    foundTime = foundTime ?: "20:00"
                }
                Regex("""明早|明天早上|明天上午""").containsMatchIn(working) -> {
                    removeSpan(Regex("""明早|明天早上|明天上午"""))
                    foundDate = today.plusDays(1)
                    foundTime = foundTime ?: "09:00"
                }
                Regex("""明天|明日""").containsMatchIn(working) -> {
                    removeSpan(Regex("""明天|明日"""))
                    foundDate = today.plusDays(1)
                }
                Regex("""今晚|今天晚上""").containsMatchIn(working) -> {
                    removeSpan(Regex("""今晚|今天晚上"""))
                    foundDate = today
                    foundTime = foundTime ?: "20:00"
                }
                Regex("""今早|今天早上|今天上午""").containsMatchIn(working) -> {
                    removeSpan(Regex("""今早|今天早上|今天上午"""))
                    foundDate = today
                    foundTime = foundTime ?: "09:00"
                }
                Regex("""今天|今日""").containsMatchIn(working) -> {
                    removeSpan(Regex("""今天|今日"""))
                    foundDate = today
                }
            }
        }

        // 4. Explicit HH:mm or HH：mm (with optional 上午/下午/晚上/早上/中午 prefix)
        val hhmmRegex = Regex("""(早上|上午|中午|下午|晚上|今晚|明晚)?\s*([01]?\d|2[0-3])[:：]([0-5]\d)(?!\d)""")
        hhmmRegex.find(working)?.let { m ->
            val period = m.groupValues[1]
            var h = m.groupValues[2].toInt()
            val min = m.groupValues[3].toInt()
            if (period in listOf("下午", "晚上", "今晚", "明晚") && h in 1..11) h += 12
            if (period == "中午" && h in 1..10) h += 12
            val formatted = formatTime(h, min)
            if (formatted != null) {
                foundTime = formatted
                if (period == "今晚") foundDate = foundDate ?: today
                if (period == "明晚") foundDate = foundDate ?: today.plusDays(1)
                if (foundDate == null) {
                    inferredToday = true
                    foundDate = today
                }
                working = working.removeRange(m.range)
            }
        }

        // 5. Spoken Chinese time: (上午|下午|晚上)? X点(半|YY分)?
        val spokenRegex = Regex("""(早上|上午|中午|下午|晚上)?\s*(\d{1,2}|十二|十一|十|[一二两三四五六七八九零])点(半|([0-5]?\d)分?)?""")
        spokenRegex.find(working)?.let { m ->
            val period = m.groupValues[1]
            var h = parseHour(m.groupValues[2])
            val tail = m.groupValues[3]
            val min = when {
                tail == "半" -> 30
                m.groupValues[4].isNotEmpty() -> m.groupValues[4].toIntOrNull() ?: 0
                else -> 0
            }
            if (h != null) {
                if (period in listOf("下午", "晚上") && h in 1..11) h += 12
                if (period == "中午" && h in 1..10) h += 12
                val formatted = formatTime(h, min)
                if (formatted != null && (foundTime == null || m.groupValues[0].contains("点"))) {
                    foundTime = formatted
                    if (foundDate == null) {
                        inferredToday = true
                        foundDate = today
                    }
                    working = working.removeRange(m.range)
                }
            }
        }

        // Clean leftover whitespace & stray leading/trailing punctuation
        val cleaned = working
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '\t', ',', '，', '。', '、', '-', '·')
            .ifBlank { input.trim() }

        return ParsedDateResult(
            date = foundDate?.toString(),
            time = foundTime,
            cleanedTitle = cleaned
        ).also {
            // Avoid lint warning on unused inferredToday if kept for future heuristics
            @Suppress("UNUSED_EXPRESSION")
            inferredToday
        }
    }
}
