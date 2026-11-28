package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/**
 * API 24-safe local calendar utilities using GregorianCalendar and epoch days.
 */
object DateUtils {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return ymdToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun currentYearMonth(): String {
        val cal = Calendar.getInstance()
        return formatYearMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatYearMonth(year: Int, month1Based: Int): String =
        String.format(Locale.US, "%04d-%02d", year, month1Based)

    fun parseYearMonth(yearMonth: String): Pair<Int, Int> {
        val parts = yearMonth.split("-")
        if (parts.size != 2) {
            val cal = Calendar.getInstance()
            return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
        }
        val year = parts[0].toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (parts[1].toIntOrNull() ?: 1).coerceIn(1, 12)
        return year to month
    }

    fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
        val (year, month) = parseYearMonth(yearMonth)
        val cal = GregorianCalendar(year, month - 1, 1)
        cal.add(Calendar.MONTH, deltaMonths)
        return formatYearMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun lastNYearMonths(endYearMonth: String, count: Int): List<String> {
        return ((count - 1) downTo 0).map { offset ->
            shiftYearMonth(endYearMonth, -offset)
        }
    }

    fun daysInMonth(yearMonth: String): Int {
        val (year, month) = parseYearMonth(yearMonth)
        val cal = GregorianCalendar(year, month - 1, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstEpochDayOfMonth(yearMonth: String): Long {
        val (year, month) = parseYearMonth(yearMonth)
        return ymdToEpochDay(year, month, 1)
    }

    fun lastEpochDayOfMonth(yearMonth: String): Long {
        val (year, month) = parseYearMonth(yearMonth)
        return ymdToEpochDay(year, month, daysInMonth(yearMonth))
    }

    /**
     * Elapsed days in the given month for calculating accurate daily average:
     * - Current month: days elapsed up to today (inclusive, min 1)
     * - Past month: full daysInMonth
     * - Future month: 1
     */
    fun elapsedDaysInMonth(yearMonth: String): Int {
        val today = todayEpochDay()
        val firstDay = firstEpochDayOfMonth(yearMonth)
        val totalDays = daysInMonth(yearMonth)
        val lastDay = firstDay + totalDays - 1
        return when {
            today < firstDay -> 1
            today > lastDay -> totalDays
            else -> ((today - firstDay) + 1L).toInt().coerceIn(1, totalDays)
        }
    }

    fun remainingDaysInMonth(yearMonth: String): Int {
        val total = daysInMonth(yearMonth)
        val elapsed = elapsedDaysInMonth(yearMonth)
        return max(0, total - elapsed)
    }

    fun ymdToEpochDay(year: Int, month1Based: Int, dayOfMonth: Int): Long {
        val utc = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month1Based - 1, dayOfMonth, 0, 0, 0)
        }
        return utc.timeInMillis / MILLIS_PER_DAY
    }

    fun epochDayToYmd(epochDay: Long): Triple<Int, Int, Int> {
        val utc = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return Triple(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH) + 1,
            utc.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun yearMonthFromEpochDay(epochDay: Long): String {
        val (y, m, _) = epochDayToYmd(epochDay)
        return formatYearMonth(y, m)
    }

    fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

    fun utcMillisToEpochDay(utcMillis: Long): Long {
        val utc = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return ymdToEpochDay(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH) + 1,
            utc.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatMonthFull(yearMonth: String): String {
        val (year, month) = parseYearMonth(yearMonth)
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, 1)
        }
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(cal.timeInMillis))
    }

    fun formatMonthShort(yearMonth: String): String {
        val (year, month) = parseYearMonth(yearMonth)
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, 1)
        }
        val sdf = SimpleDateFormat("MMM", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(cal.timeInMillis))
    }

    fun formatDayHeader(epochDay: Long): String {
        val today = todayEpochDay()
        return when (epochDay) {
            today -> "Today · ${formatShortDate(epochDay)}"
            today - 1L -> "Yesterday · ${formatShortDate(epochDay)}"
            else -> {
                val sdf = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.format(Date(epochDay * MILLIS_PER_DAY))
            }
        }
    }

    fun formatShortDate(epochDay: Long): String {
        val sdf = SimpleDateFormat("MMM d", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDay * MILLIS_PER_DAY))
    }

    fun formatMediumDate(epochDay: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDay * MILLIS_PER_DAY))
    }
}
