package com.cloudtodo.util

import java.time.DayOfWeek
import java.time.LocalDate

object RecurrenceHelper {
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
            "monthly" -> base.plusMonths(1) // java.time clamps month-end automatically (Jan 31 -> Feb 28)
            else -> return null
        }
        return next.toString()
    }
}
