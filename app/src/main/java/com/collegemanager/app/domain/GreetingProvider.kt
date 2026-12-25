package com.collegemanager.app.domain

import java.time.LocalDate
import java.time.LocalTime

/**
 * Returns a festive greeting on known holidays, otherwise a time-based greeting.
 */
object GreetingProvider {

    private fun fallbackGreeting(): String = when (LocalTime.now().hour) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        else -> "Good Evening"
    }

    /** Fixed-date holidays keyed by (month, day). */
    private val FIXED = mapOf(
        Pair(1, 1) to "Happy New Year",
        Pair(1, 26) to "Happy Republic Day",
        Pair(8, 15) to "Happy Independence Day",
        Pair(10, 2) to "Gandhi Jayanti",
        Pair(12, 25) to "Merry Christmas"
    )

    /**
     * Major lunar festivals for 2025–2028, keyed by "yyyy-MM-dd".
     * Dates are the widely observed public-holiday dates.
     */
    private val LUNAR = mapOf(
        // 2025
        "2025-03-14" to "Happy Holi",
        "2025-03-31" to "Eid Mubarak",
        "2025-08-09" to "Happy Raksha Bandhan",
        "2025-09-05" to "Happy Janmashtami",
        "2025-10-20" to "Happy Diwali",
        // 2026
        "2026-03-04" to "Happy Holi",
        "2026-03-20" to "Eid Mubarak",
        "2026-08-28" to "Happy Raksha Bandhan",
        "2026-09-04" to "Happy Janmashtami",
        "2026-10-20" to "Happy Dussehra",
        "2026-11-08" to "Happy Diwali",
        // 2027
        "2027-03-22" to "Happy Holi",
        "2027-03-10" to "Eid Mubarak",
        "2027-08-17" to "Happy Raksha Bandhan",
        "2027-08-25" to "Happy Janmashtami",
        "2027-10-09" to "Happy Dussehra",
        "2027-10-29" to "Happy Diwali",
        // 2028
        "2028-03-11" to "Happy Holi",
        "2028-02-26" to "Eid Mubarak",
        "2028-08-04" to "Happy Raksha Bandhan",
        "2028-09-13" to "Happy Janmashtami",
        "2028-09-27" to "Happy Dussehra",
        "2028-10-17" to "Happy Diwali"
    )

    /** Time-of-day greeting only (no festival override). */
    fun timeGreeting(): String = fallbackGreeting()

    fun greetingFor(date: LocalDate = LocalDate.now()): String {
        FIXED[Pair(date.monthValue, date.dayOfMonth)]?.let { return it }
        LUNAR[date.toString()]?.let { return it }
        return fallbackGreeting()
    }
}
