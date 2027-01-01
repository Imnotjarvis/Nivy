package com.nivy.wallet.utils

import com.nivy.base.time.INSTANT_MAX_SAFE
import com.nivy.base.time.INSTANT_MIN_SAFE
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// A timestamp for file names, like 20261030-0915.
fun LocalDateTime.getISOFormattedDateTime(): String = this.format("yyyyMMdd-HHmm")

fun LocalDateTime.format(
    pattern: String
): String {
    return this.format(
        DateTimeFormatter.ofPattern(pattern)
    )
}

fun LocalDate.formatLocal(pattern: String): String {
    return this.format(
        DateTimeFormatter
            .ofPattern(pattern)
            .withLocale(Locale.ENGLISH) // the app is in English, month and day names included
    )
}

fun nivyMinTime(): Instant = INSTANT_MIN_SAFE

fun nivyMaxTime(): Instant = INSTANT_MAX_SAFE
