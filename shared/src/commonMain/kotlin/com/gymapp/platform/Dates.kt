package com.gymapp.platform

import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

/*
 * Small helpers over kotlinx-datetime with the java.time names the app was written with,
 * so the shared code reads the same on Android and iOS.
 */

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

fun LocalDate.plusDays(n: Long): LocalDate = plus(n, DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Long): LocalDate = minus(n, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(n: Long): LocalDate = plus(n * 7, DateTimeUnit.DAY)
fun LocalDate.minusWeeks(n: Long): LocalDate = minus(n * 7, DateTimeUnit.DAY)
fun LocalDate.plusMonths(n: Long): LocalDate = plus(n, DateTimeUnit.MONTH)
fun LocalDate.isBefore(other: LocalDate): Boolean = this < other
fun LocalDate.isAfter(other: LocalDate): Boolean = this > other
fun LocalDate.toEpochDay(): Long = toEpochDays()
fun epochDay(day: Long): LocalDate = LocalDate.fromEpochDays(day)
fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, monthNumber, day)
fun LocalDate.lengthOfMonth(): Int = YearMonth(year, monthNumber).lengthOfMonth()

/** Days from [this] to [other] (negative if [other] is earlier). */
fun LocalDate.daysTo(other: LocalDate): Long = other.toEpochDay() - toEpochDay()

/** The local date at [millis]. */
fun dateOfMillis(millis: Long): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** Local midnight at the start of this date, in millis. */
fun LocalDate.startOfDayMillis(): Long = atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

/** The date at [millis] read in UTC (the Material date picker works in UTC). */
fun utcDateOfMillis(millis: Long): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
fun LocalDate.utcStartMillis(): Long = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

fun DayOfWeek.plusDays(n: Int): DayOfWeek = DayOfWeek(((isoDayNumber - 1 + n) % 7 + 7) % 7 + 1)

/** The [first] day of the week on or before this date. */
fun LocalDate.previousOrSame(first: DayOfWeek): LocalDate =
    minusDays((((dayOfWeek.isoDayNumber - first.isoDayNumber) % 7 + 7) % 7).toLong())

/** The first day of the week where the phone is set up (Sunday in the US, Monday in much of Europe). */
expect fun firstDayOfWeek(): DayOfWeek

data class YearMonth(val year: Int, val month: Int) {
    fun atDay(day: Int): LocalDate = LocalDate(year, month, day)
    fun lengthOfMonth(): Int {
        val next = if (month == 12) LocalDate(year + 1, 1, 1) else LocalDate(year, month + 1, 1)
        return (next.toEpochDays() - LocalDate(year, month, 1).toEpochDays()).toInt()
    }
    companion object {
        fun from(d: LocalDate) = YearMonth(d.year, d.monthNumber)
    }
}

private val monthNames = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)
private val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun DayOfWeek.fullName(): String = dayNames[isoDayNumber - 1]
fun DayOfWeek.shortName(): String = fullName().take(3)
fun DayOfWeek.narrowName(): String = fullName().take(1)

/**
 * A date pattern in the java.time style. Supports EEEE, EEE, MMMM, MMM, M, d, dd, yyyy, h, hh,
 * H, HH, mm, a and literal text.
 */
class DateFmt(private val pattern: String) {
    fun format(date: LocalDate, hour: Int = 0, minute: Int = 0): String {
        val sb = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            var n = 1
            while (i + n < pattern.length && pattern[i + n] == c) n++
            when (c) {
                'E' -> sb.append(if (n >= 4) date.dayOfWeek.fullName() else date.dayOfWeek.shortName())
                'M' -> sb.append(
                    when {
                        n >= 4 -> monthNames[date.monthNumber - 1]
                        n == 3 -> monthNames[date.monthNumber - 1].take(3)
                        n == 2 -> date.monthNumber.toString().padStart(2, '0')
                        else -> date.monthNumber.toString()
                    },
                )
                'd' -> sb.append(date.dayOfMonth.toString().padStart(n, '0'))
                'y' -> sb.append(if (n == 2) (date.year % 100).toString().padStart(2, '0') else date.year.toString())
                'h' -> sb.append((if (hour % 12 == 0) 12 else hour % 12).toString().padStart(n, '0'))
                'H' -> sb.append(hour.toString().padStart(n, '0'))
                'm' -> sb.append(minute.toString().padStart(2, '0'))
                'a' -> sb.append(if (hour < 12) "AM" else "PM")
                else -> sb.append(c.toString().repeat(n))
            }
            i += n
        }
        return sb.toString()
    }

    /** Formats the local date and time at [millis]. */
    fun formatMillis(millis: Long): String {
        val t = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())
        return format(t.date, t.hour, t.minute)
    }

    companion object {
        fun ofPattern(pattern: String) = DateFmt(pattern)
    }
}

fun LocalDate.format(f: DateFmt): String = f.format(this)
