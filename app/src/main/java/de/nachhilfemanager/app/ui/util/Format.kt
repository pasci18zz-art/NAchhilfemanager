package de.nachhilfemanager.app.ui.util

import de.nachhilfemanager.app.data.db.LessonEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

val German: Locale = Locale.GERMANY

private val longDate = DateTimeFormatter.ofPattern("EEEE, d. MMMM", German)
private val longDateYear = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", German)
private val shortDate = DateTimeFormatter.ofPattern("EE, d.M.", German)
private val mediumDate = DateTimeFormatter.ofPattern("d. MMMM yyyy", German)
private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", German)
private val monthShort = DateTimeFormatter.ofPattern("MMM", German)

fun LocalDate.formatLong(): String =
    (if (year == LocalDate.now().year) longDate else longDateYear).format(this)

fun LocalDate.formatShort(): String = shortDate.format(this).replace("..", ".")
fun LocalDate.formatMedium(): String = mediumDate.format(this)
fun LocalDate.formatMonthYear(): String = monthYear.format(this).replaceFirstChar { it.uppercase() }
fun LocalDate.formatMonthShort(): String = monthShort.format(this).removeSuffix(".").uppercase(German)
fun LocalDate.weekdayShort(): String = DateTimeFormatter.ofPattern("EE", German).format(this).removeSuffix(".")

fun minutesToTime(m: Int): String = "%02d:%02d".format(m / 60, m % 60)
fun minutesToLocalTime(m: Int): LocalTime = LocalTime.of((m / 60).coerceIn(0, 23), m % 60)
fun LocalTime.toMinutes(): Int = hour * 60 + minute

fun LessonEntity.dateValue(): LocalDate = LocalDate.ofEpochDay(date)
fun LessonEntity.timeRange(): String = "${minutesToTime(startMinute)} – ${minutesToTime(endMinute)}"
fun LessonEntity.durationMinutes(): Int = (endMinute - startMinute).coerceAtLeast(0)
fun LessonEntity.startDateTime(): LocalDateTime = dateValue().atTime(minutesToLocalTime(startMinute))
fun LessonEntity.endDateTime(): LocalDateTime = dateValue().atTime(minutesToLocalTime(endMinute.coerceAtMost(23 * 60 + 59)))

fun durationText(minutes: Int): String = when {
    minutes < 60 -> "$minutes Min."
    minutes % 60 == 0 -> "${minutes / 60} Std."
    else -> "${minutes / 60} Std. ${minutes % 60} Min."
}

fun relativeDay(date: LocalDate, today: LocalDate = LocalDate.now()): String {
    val diff = ChronoUnit.DAYS.between(today, date)
    return when {
        diff == 0L -> "Heute"
        diff == 1L -> "Morgen"
        diff == 2L -> "Übermorgen"
        diff == -1L -> "Gestern"
        diff in 3..13 -> "in $diff Tagen"
        diff in -13..-2 -> "vor ${-diff} Tagen"
        diff in 14..60 -> "in ${diff / 7} Wochen"
        diff in -60..-14 -> "vor ${-diff / 7} Wochen"
        else -> date.formatMedium()
    }
}

fun greeting(time: LocalTime = LocalTime.now()): String = when (time.hour) {
    in 5..10 -> "Guten Morgen"
    in 11..16 -> "Guten Tag"
    in 17..21 -> "Guten Abend"
    else -> "Gute Nacht"
}

fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(German, "%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(German, "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format(German, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
}

fun pagesText(n: Int) = if (n == 1) "1 Seite" else "$n Seiten"

fun lessonsText(n: Int) = if (n == 1) "1 Termin" else "$n Termine"

fun studentsText(n: Int) = when (n) {
    0 -> "Keine Schüler"
    1 -> "1 Schüler:in"
    else -> "$n Schüler:innen"
}
