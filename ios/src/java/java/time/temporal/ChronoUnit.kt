package java.time.temporal

import java.time.LocalDate

enum class ChronoUnit(internal val seconds: Long) {
    SECONDS(1), MINUTES(60), HOURS(3600), DAYS(86_400);

    fun between(a: LocalDate, b: LocalDate): Long { check(this == DAYS); return b.toEpochDay() - a.toEpochDay() }
}
