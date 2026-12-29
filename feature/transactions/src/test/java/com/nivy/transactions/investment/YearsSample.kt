package com.nivy.transactions.investment

import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.times
import com.nivy.transactions.investment.HistorySample.update
import java.time.YearMonth

/** Invented accounts for the return of each of their years and the list of their updates, as of November 24, 2026. */
internal object YearsSample {
    /** 2,000 in January 2022 and 150 a month since, updated as each year ended: at a loss in the first. */
    val EachYear = history(
        moves = listOf(move("2022-01-10", 2_000.0)) + monthly(from = "2022-02", months = 58, amount = 150.0),
        updates = listOf(
            update("2022-12-28", 3_365.4),
            update("2023-12-29", 5_777.7),
            update("2024-12-30", 8_320.85),
            update("2025-12-29", 10_519.05),
            update("2026-11-22", 13_030.95),
        ),
    )

    /** Without an update near the end of 2022, 2023 and 2025, and at a loss since 2024 ended. */
    val Joined = history(
        moves = listOf(move("2021-03-01", 1_500.0)) + monthly(from = "2021-04", months = 68, amount = 100.0),
        updates = listOf(
            update("2021-12-30", 2_490.0),
            update("2024-12-28", 6_730.5),
            update("2026-11-20", 8_410.25),
        ),
    )

    /** Last updated in June 2025, with nothing gained by the end of 2024. */
    val Stopped = history(
        moves = listOf(move("2024-02-01", 1_000.0)),
        updates = listOf(update("2024-12-20", 1_000.0), update("2025-06-14", 1_062.0)),
    )

    /** Five updates: the first at a gain, then with money in, with money out, at a loss, and with nothing gained. */
    val FiveUpdates = history(
        moves = listOf(
            move("2026-08-03", 3_000.0),
            move("2026-09-05", 450.0),
            move("2026-10-05", -800.0),
        ),
        updates = listOf(
            update("2026-08-30", 3_048.2),
            update("2026-09-20", 3_571.35),
            update("2026-10-18", 2_846.9),
            update("2026-11-08", 2_405.15, cash = 250.0),
            update("2026-11-23", 2_405.15, cash = 250.0),
        ),
    )

    /** The years a hundred times over, and the updates ten times. */
    val LargeYears = EachYear.times(100)
    val LargeUpdates = FiveUpdates.times(10)

    // On the 5th of each of these months.
    private fun monthly(from: String, months: Long, amount: Double) = (0L..<months).map {
        move("${YearMonth.parse(from).plusMonths(it)}-05", amount)
    }
}
