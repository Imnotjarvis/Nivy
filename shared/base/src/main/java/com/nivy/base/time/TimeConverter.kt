package com.nivy.base.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

interface TimeConverter {
    fun Instant.toLocalDateTime(): LocalDateTime
    fun Instant.toLocalDate(): LocalDate
    fun Instant.toLocalTime(): LocalTime

    fun LocalDateTime.toUTC(): Instant
}

/** The local day of this moment, as [timeConverter] has it. */
fun Instant.localDate(timeConverter: TimeConverter): LocalDate = with(timeConverter) { toLocalDate() }

/** When [day] starts. */
fun TimeConverter.startOf(day: LocalDate): Instant = day.atStartOfDay().toUTC()

/**
 * The last moment of [day], right before the next one starts: where the clocks go back at midnight, the
 * second of its two last hours is still in it.
 */
fun TimeConverter.endOf(day: LocalDate): Instant = startOf(day.plusDays(1)).minusNanos(1)
