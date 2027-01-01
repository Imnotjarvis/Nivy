package com.nivy.budgets.insights

import com.nivy.budgets.SampleRange
import com.nivy.budgets.buckets.Bucket
import com.nivy.budgets.buckets.CarryLines
import com.nivy.budgets.buckets.ChartScale
import com.nivy.budgets.buckets.LeftByDay
import com.nivy.budgets.buckets.PaceNote
import com.nivy.budgets.range.NotOver
import com.nivy.budgets.range.PartTime
import com.nivy.budgets.range.RangeTimes
import com.nivy.budgets.range.SalaryBar
import com.nivy.budgets.range.SalaryBucket
import com.nivy.budgets.range.SalaryLeft
import com.nivy.budgets.range.SalaryWent
import com.nivy.budgets.range.SoFar
import com.nivy.budgets.range.SoFarBar
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.BarLook
import com.nivy.wallet.ui.insights.ScreenPanel
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * The JSON an answer keeps of each panel the Budgets tab lends it, typed out: a name that changed would
 * leave the answers already kept without their panel.
 */
class BudgetsKeptTest {
    @Test
    fun `the buckets held are kept as this, and so a kept answer still draws`() = BudgetsScreenPanels.BucketsHeld.keeps(
        shown = BucketsHeldShown(
            currency = "EUR",
            since = YearMonth.of(2026, 10),
            times = OctoberAndNovember,
            soFar = SoFar(
                bars = listOf(SoFarBar(200.0, 400.0, 186.5), SoFarBar(500.0, 800.0, 707.3)),
                invested = 500.0,
                investedAMonth = 250.0,
                setAside = 800.0,
                carried = 186.5,
                leftNow = 520.8,
            ),
        ),
        serializer = BucketsHeldShown.serializer(),
        json = """
            {
              "currency": "EUR",
              "since": "2026-10",
              "times": {
                "parts": [{"month": "2026-10"}, {"month": "2026-11", "look": "NotFinishedYet", "running": true}]
              },
              "soFar": {
                "bars": [
                  {"invested": 200.0, "setAside": 400.0, "notSpent": 186.5},
                  {"invested": 500.0, "setAside": 800.0, "notSpent": 707.3}
                ],
                "invested": 500.0,
                "investedAMonth": 250.0,
                "setAside": 800.0,
                "carried": 186.5,
                "leftNow": 520.8
              }
            }
        """,
    )

    @Test
    fun `the salary's bars are kept as this, and so a kept answer still draws`() = BudgetsScreenPanels.SalaryBars.keeps(
        shown = SalaryBarsShown(
            currency = "EUR",
            times = OctoberAndNovember,
            went = SalaryWent(
                bars = listOf(
                    SalaryBar(2_000.0, listOf(512.0, 200.0, 400.0, 701.5)),
                    SalaryBar(2_000.0, listOf(560.0, 300.0, 400.0, 219.2)),
                ),
                buckets = listOf(
                    SalaryBucket(Bucket.Bills, 1_072.0, 536.0, 268),
                    SalaryBucket(Bucket.SpendingMoney, 920.7, 613.8, 230),
                ),
                notSpent = SalaryLeft(707.3, NotOver(520.8, toCome = false), 177),
                leftOut = LeftOut(invested = 50.0),
            ),
        ),
        serializer = SalaryBarsShown.serializer(),
        json = """
            {
              "currency": "EUR",
              "times": {
                "parts": [{"month": "2026-10"}, {"month": "2026-11", "look": "NotFinishedYet", "running": true}]
              },
              "went": {
                "bars": [
                  {"salary": 2000.0, "stack": [512.0, 200.0, 400.0, 701.5]},
                  {"salary": 2000.0, "stack": [560.0, 300.0, 400.0, 219.2]}
                ],
                "buckets": [
                  {"bucket": "Bills", "amount": 1072.0, "aMonth": 536.0, "tenths": 268},
                  {"bucket": "SpendingMoney", "amount": 920.7, "aMonth": 613.8, "tenths": 230}
                ],
                "notSpent": {"amount": 707.3, "notOver": {"amount": 520.8, "toCome": false}, "tenths": 177},
                "leftOut": {"invested": 50.0}
              }
            }
        """,
    )

    // As the app wrote it while what's left out was a type of this panel's own.
    @Test
    fun `an answer saved before, with all the statistics left out of the salary, reads as it's kept now`() {
        // given: October and November, with what was spent by choice left out too, which isn't the salary's
        val months = SampleRange.parts.takeLast(2).toImmutableList()
        val leftOut = LeftOut(spending = 90.0, income = 300.0, bills = 120.0, invested = 500.0, withdrawn = 80.0)
        val range = SampleRange.copy(parts = months, months = months, leftOut = leftOut)

        listOf(
            true to """{"income":300.0,"bills":120.0,"invested":500.0,"withdrawn":80.0}""",
            false to """{"bills":120.0,"invested":500.0,"withdrawn":80.0}""",
        ).forEach { (salaryFromIncome, keptLeftOut) ->
            BudgetsScreenPanels.SalaryBars.keeps(
                shown = salaryBarsShown(range, "EUR", startDayOfMonth = 1, salaryFromIncome).shouldNotBeNull(),
                serializer = SalaryBarsShown.serializer(),
                json = """
                    {"currency":"EUR","times":{"parts":[{"month":"2026-10"},
                    {"month":"2026-11","look":"NotFinishedYet","running":true}]},
                    "went":{"bars":[{"salary":2000.0,"stack":[512.0,200.0,400.0,701.5]},
                    {"salary":2000.0,"stack":[560.0,300.0,400.0,219.2]}],
                    "buckets":[{"bucket":"Bills","amount":1072.0,"aMonth":536.0,"tenths":268},
                    {"bucket":"Investments","amount":500.0,"aMonth":250.0,"tenths":125},
                    {"bucket":"SetAside","amount":800.0,"aMonth":400.0,"tenths":200},
                    {"bucket":"SpendingMoney","amount":920.7,"aMonth":613.8000000000001,"tenths":230}],
                    "notSpent":{"amount":707.3,"notOver":{"amount":520.8,"toCome":false},"tenths":177},
                    "leftOut":$keptLeftOut}}
                """,
            )
        }
    }

    @Test
    fun `that the running month waited for its income is kept with both`() {
        BudgetsScreenPanels.BucketsHeld.keeps(
            shown = BucketsHeldShown(
                currency = "EUR",
                since = YearMonth.of(2026, 10),
                times = OctoberAndNovember,
                soFar = SoFar(
                    bars = listOf(null, null),
                    invested = 0.0,
                    investedAMonth = 0.0,
                    setAside = 400.0,
                    carried = 100.0,
                    leftNow = null,
                    awaitsIncome = true,
                ),
            ),
            serializer = BucketsHeldShown.serializer(),
            json = """
                {
                  "currency": "EUR",
                  "since": "2026-10",
                  "times": {
                    "parts": [{"month": "2026-10"}, {"month": "2026-11", "look": "NotFinishedYet", "running": true}]
                  },
                  "soFar": {
                    "bars": [null, null],
                    "invested": 0.0,
                    "investedAMonth": 0.0,
                    "setAside": 400.0,
                    "carried": 100.0,
                    "leftNow": null,
                    "awaitsIncome": true
                  }
                }
            """,
        )
        BudgetsScreenPanels.SalaryBars.keeps(
            shown = SalaryBarsShown(
                currency = "EUR",
                times = OctoberAndNovember,
                went = SalaryWent(
                    bars = List(2) { SalaryBar(0.0, listOf(0.0, 0.0, 0.0, 0.0)) },
                    buckets = emptyList(),
                    notSpent = SalaryLeft(100.0, notOver = null, tenths = 50, awaitsIncome = true),
                ),
            ),
            serializer = SalaryBarsShown.serializer(),
            json = """
                {
                  "currency": "EUR",
                  "times": {
                    "parts": [{"month": "2026-10"}, {"month": "2026-11", "look": "NotFinishedYet", "running": true}]
                  },
                  "went": {
                    "bars": [
                      {"salary": 0.0, "stack": [0.0, 0.0, 0.0, 0.0]},
                      {"salary": 0.0, "stack": [0.0, 0.0, 0.0, 0.0]}
                    ],
                    "buckets": [],
                    "notSpent": {"amount": 100.0, "notOver": null, "tenths": 50, "awaitsIncome": true}
                  }
                }
            """,
        )
    }

    @Test
    fun `the spending money left is kept as this, and so a kept answer still draws`() =
        BudgetsScreenPanels.SpendingLeft.keeps(
            shown = SpendingLeftShown(
                currency = "EUR",
                left = 470.8,
                free = 740.0,
                byDay = LeftByDay(
                    firstDay = LocalDate.of(2026, 11, 1),
                    days = 30,
                    left = listOf(740.0, 740.0, 520.8),
                    scale = ChartScale(low = 0.0, high = 740.0),
                    later = listOf(520.8, 470.8),
                ),
                pace = PaceNote.Behind(219.87),
                chargedLater = 50.0,
            ),
            serializer = SpendingLeftShown.serializer(),
            json = """
                {
                  "currency": "EUR",
                  "left": 470.8,
                  "free": 740.0,
                  "byDay": {
                    "firstDay": "2026-11-01",
                    "days": 30,
                    "left": [740.0, 740.0, 520.8],
                    "scale": {"low": 0.0, "high": 740.0},
                    "later": [520.8, 470.8]
                  },
                  "pace": {"type": "behind", "amount": 219.87},
                  "chargedLater": 50.0
                }
            """,
        )

    @Test
    fun `the spending money left is kept with what earlier months carry into it, while they do`() =
        BudgetsScreenPanels.SpendingLeft.keeps(
            shown = SpendingLeftShown(
                currency = "EUR",
                left = 520.8,
                free = 740.0,
                byDay = LeftByDay(
                    firstDay = LocalDate.of(2026, 11, 1),
                    days = 30,
                    left = listOf(740.0, 520.8),
                    scale = ChartScale(low = 0.0, high = 740.0),
                ),
                pace = PaceNote.Ahead(150.8),
                carry = CarryLines(
                    carried = -100.0,
                    inAll = 420.8,
                    first = YearMonth.of(2026, 9),
                    last = YearMonth.of(2026, 10),
                ),
            ),
            serializer = SpendingLeftShown.serializer(),
            json = """
                {
                  "currency": "EUR",
                  "left": 520.8,
                  "free": 740.0,
                  "byDay": {
                    "firstDay": "2026-11-01",
                    "days": 30,
                    "left": [740.0, 520.8],
                    "scale": {"low": 0.0, "high": 740.0}
                  },
                  "pace": {"type": "ahead", "amount": 150.8},
                  "carry": {"carried": -100.0, "inAll": 420.8, "first": "2026-09", "last": "2026-10"}
                }
            """,
        )

    @Test
    fun `what can't be drawn isn't, a month without its bar or a chart without its start`() {
        BudgetsScreenPanels.SalaryBars.drawing(
            Json.parseToJsonElement(
                """
                    {
                      "currency": "EUR",
                      "times": {"parts": [{"month": "2026-10"}, {"month": "2026-11"}]},
                      "went": {
                        "bars": [{"salary": 2000.0, "stack": [512.0, 200.0, 400.0, 701.5]}],
                        "buckets": [],
                        "notSpent": {"amount": 186.5, "notOver": null, "tenths": 93}
                      }
                    }
                """
            )
        ).shouldBeNull()
        BudgetsScreenPanels.SpendingLeft.drawing(
            Json.parseToJsonElement(
                """
                    {
                      "currency": "EUR",
                      "left": 740.0,
                      "free": 740.0,
                      "byDay": {
                        "firstDay": "2026-11-01", "days": 30, "left": [], "scale": {"low": 0.0, "high": 740.0}
                      },
                      "pace": {"type": "ahead", "amount": 0.0}
                    }
                """
            )
        ).shouldBeNull()
    }

    // [shown] is kept as [json], which reads as it again, and which this panel draws.
    private fun <T : Any> ScreenPanel<T>.keeps(shown: T, serializer: KSerializer<T>, json: String) {
        val kept = Json.parseToJsonElement(json)
        Json.encodeToJsonElement(serializer, shown) shouldBe kept
        Json.decodeFromJsonElement(serializer, kept) shouldBe shown
        drawing(kept).shouldNotBeNull()
    }

    private companion object {
        val OctoberAndNovember = RangeTimes(
            parts = listOf(
                PartTime(YearMonth.of(2026, 10)),
                PartTime(YearMonth.of(2026, 11), BarLook.NotFinishedYet, running = true),
            ),
        )
    }
}
