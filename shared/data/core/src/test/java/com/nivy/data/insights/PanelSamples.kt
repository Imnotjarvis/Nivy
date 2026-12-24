package com.nivy.data.insights

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.YearMonth

private fun amount(value: Double, written: String) = SavedValue(value, SavedMeasure.Amount, written)

private val Spent = amount(573.16, "573.16\u00A0EUR")

/**
 * A panel of each shape, as an answer keeps them: buckets and series, figures with a trend, the split as
 * asked, budgets, a goal, categories in their colors, a kind with a month and a change, and one of Nivy's
 * own, with all it shows.
 */
internal val PanelsOfEachShape = listOf(
    SavedPanel(
        kind = "bars",
        title = "Shopping by month",
        finding = "Shopping was highest in November, at 425.00\u00A0EUR",
        notes = listOf("270.44\u00A0EUR a month on average"),
        buckets = listOf(SavedBucket("2026-10", "October"), SavedBucket("2026-11", "November")),
        series = listOf(SavedSeries("Shopping", SavedMeasure.Amount, listOf(281.0, 425.0))),
        highlight = 1,
    ),
    SavedPanel(
        kind = "tiles",
        title = "This month",
        finding = "573.16\u00A0EUR spent by choice",
        notes = emptyList(),
        items = listOf(
            SavedItem("Spent", Spent, note = "By choice", trend = listOf(null, 1_232.66, 573.16)),
            SavedItem("Weekends", SavedValue(0.4123, SavedMeasure.Share, "41.2%"), note = ""),
            SavedItem("Purchases", SavedValue(62.0, SavedMeasure.Count, "62"), note = ""),
        ),
    ),
    SavedPanel(
        kind = "split",
        title = "Your salary split",
        finding = "Setting aside 40% leaves 440.00\u00A0EUR of spending money",
        notes = emptyList(),
        split = SavedSplit(
            now = SavedSplitParts(
                salary = amount(2_400.0, "2,400.00\u00A0EUR"),
                bills = amount(900.0, "900.00\u00A0EUR"),
                investments = amount(100.0, "100.00\u00A0EUR"),
                setAside = amount(240.0, "240.00\u00A0EUR"),
                spendingMoney = amount(1_160.0, "1,160.00\u00A0EUR"),
                left = amount(586.84, "586.84\u00A0EUR"),
            ),
            asked = SavedSplitParts(
                salary = amount(2_400.0, "2,400.00\u00A0EUR"),
                bills = amount(900.0, "900.00\u00A0EUR"),
                investments = amount(100.0, "100.00\u00A0EUR"),
                setAside = amount(960.0, "960.00\u00A0EUR"),
                spendingMoney = amount(440.0, "440.00\u00A0EUR"),
                left = amount(-133.16, "-133.16\u00A0EUR"),
            ),
        ),
        rate = 0.4,
    ),
    SavedPanel(
        kind = "budgets",
        title = "Budgets",
        finding = "Groceries went over in 3 of 4 months",
        notes = emptyList(),
        budgets = listOf(
            SavedBudget(
                name = "Groceries",
                spent = amount(1_686.7, "1,686.70\u00A0EUR"),
                limit = amount(1_577.42, "1,577.42\u00A0EUR"),
            ),
        ),
    ),
    SavedPanel(
        kind = "progress",
        title = "Spending money",
        finding = "586.84\u00A0EUR of it is left",
        notes = emptyList(),
        items = listOf(SavedItem("Spent", Spent, note = "")),
        against = amount(1_160.0, "1,160.00\u00A0EUR"),
    ),
    SavedPanel(
        kind = "stackedBars",
        title = "Where it goes",
        finding = "Groceries were 1,686.70\u00A0EUR in all",
        notes = emptyList(),
        buckets = listOf(SavedBucket("2026-10", "October"), SavedBucket("2026-11", "November")),
        series = listOf(
            SavedSeries("Shopping", SavedMeasure.Amount, listOf(281.0, 425.0), color = -9_868_084),
            SavedSeries("Groceries", SavedMeasure.Amount, listOf(402.1, 377.8), color = -13_594_260),
        ),
    ),
    SavedPanel(
        kind = "spendingLeft",
        title = "",
        finding = "",
        notes = emptyList(),
        data = buildJsonObject {
            put("left", 520.8)
            put("currency", "EUR")
            put("days", buildJsonArray { listOf(740.0, 702.5, 520.8).forEach { add(it) } })
        },
    ),
    SavedPanel(
        kind = "pace",
        title = "November's pace",
        finding = "Spending ran ahead of October's",
        notes = emptyList(),
        month = "2026-11",
        change = amount(150.0, "150.00\u00A0EUR"),
    ),
)

/** Buckets the period cuts short, one of them still running. */
internal val CutShort = PanelsOfEachShape.first().copy(
    buckets = listOf(
        SavedBucket("2026-07", "July", finished = true, whole = false),
        SavedBucket("2026-12", "December", finished = false, whole = false),
    ),
)

/** The split, counting what September and October went over. */
internal val SplitWithOver = PanelsOfEachShape.first { it.split != null }.let { panel ->
    val split = checkNotNull(panel.split)
    val over = SavedOver(
        amount = amount(100.0, "100.00\u00A0EUR"),
        first = YearMonth.of(2026, 9),
        last = YearMonth.of(2026, 10),
    )
    panel.copy(split = split.copy(now = split.now.copy(over = over)))
}
