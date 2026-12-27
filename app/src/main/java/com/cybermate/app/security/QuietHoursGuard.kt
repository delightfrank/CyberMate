package com.cybermate.app.security

import java.util.Calendar
import java.util.Locale

object QuietHoursGuard {

    fun isInQuietHours(
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        startHour: Int = 23,
        endHour: Int = 7
    ): Boolean {
        val h = hourOfDay.coerceIn(0, 23)
        val start = startHour.coerceIn(0, 23)
        val end = endHour.coerceIn(0, 23)
        return when {
            start == end -> false
            start < end -> h in start until end
            else -> h >= start || h < end
        }
    }

    fun formatQuietRange(startHour: Int, endHour: Int): String =
        String.format(Locale.US, "%02d:00 - %02d:00", startHour.coerceIn(0, 23), endHour.coerceIn(0, 23))
}
