package com.nivy.ui.time

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

interface TimeFormatter {
    fun LocalDateTime.format(style: Style): String
    fun LocalTime.format(): String
    fun Instant.formatLocal(style: Style): String

    /**
     * The [hour] of the day, from 0 to 24, on the hour, as [format] writes a time: "06:00", or
     * "6:00 AM" in 12-hour time. 24 is the day's end: "24:00", or "12:00 AM".
     */
    fun formatHour(hour: Int): String

    /**
     * The date follows the format chosen in the settings; the time follows the phone's 12/24h.
     * With the default format:
     * - Today, Aug 29
     * - Thu, Aug 29, 2025
     * - Yesterday, May 5 17:03
     * - Sep 15 22:21
     * - Oct 16 12:30 PM
     */
    sealed interface Style {
        val includeWeekDay: Boolean

        /**
         * @param includeWeekDay whether to include Yesterday/Today/Tomorrow/Mon/Tue/Wed/.../Sun
         */
        data class DateAndTime(
            override val includeWeekDay: Boolean,
        ) : Style

        /**
         * @param includeWeekDay whether to include Yesterday/Today/Tomorrow/Mon/Tue/Wed/.../Sun
         * @param withYear whether to write the year in the current year too, where the format leaves
         * it out: as a range's last day, when its first day has its year
         */
        data class DateOnly(
            override val includeWeekDay: Boolean,
            val withYear: Boolean = false,
        ) : Style
    }
}
