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
