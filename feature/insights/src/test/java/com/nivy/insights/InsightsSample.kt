package com.nivy.insights

import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedFact
import com.nivy.domain.usecase.insights.Balance
import com.nivy.domain.usecase.insights.BiggestPurchase
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.Habits
import com.nivy.domain.usecase.insights.InsightsBucket
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.domain.usecase.insights.OpenLoans
import com.nivy.domain.usecase.insights.Planned
import com.nivy.domain.usecase.insights.SalarySplit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Insights' figures for tests: the last 12 months on Dec 17, 2026, tracked since Jul 10, a total a
 * month, July only partly in the period, December running.
 */
object InsightsSample {
    val Today: LocalDate = LocalDate.of(2026, 12, 17)

    /** 3:05 PM on Dec 17, 2026, in UTC, the tests' time zone. */
    val Now: LocalDateTime = LocalDateTime.of(2026, 12, 17, 15, 5)

    val Period = InsightsPeriod(first = LocalDate.of(2026, 7, 10), last = Today)

    private val Months = listOf(
        bucket(7, "July", first = 10, finished = true),
        bucket(8, "August", finished = true),
        bucket(9, "September", finished = true),
        bucket(10, "October", finished = true),
        bucket(11, "November", finished = true),
        bucket(12, "December", last = 17, finished = false),
    )

    val Payload = InsightsPayload(
        today = Today,
        currency = "EUR",
        period = Period,
        grouping = InsightsGrouping.Month,
        buckets = Months,
        income = listOf(1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_400.0, 2_400.0),
        spending = listOf(1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
        categories = listOf(
            CategorySpending("c.1", "Rent", listOf(750.0, 750.0, 750.0, 750.0, 750.0, 750.0)),
            CategorySpending("c.2", "Groceries", listOf(210.5, 321.4, 298.1, 334.2, 332.5, 190.0)),
            CategorySpending("c.3", "Shopping", listOf(60.0, 230.0, 145.75, 281.0, 425.0, 120.0)),
        ),
        habits = Habits(
            purchases = 301,
            purchasesAverage = 61.75,
            typical = 14.5,
            weekendShare = 0.4123,
            busiest = "Saturday",
            trackedDays = 161,
            noSpendDays = 23,
            fixed = 4_910.0,
            chosen = 5_010.67,
            biggest = BiggestPurchase(amount = 289.0, category = "Shopping", day = "Nov 28"),
        ),
        budgets = Budgets(
            months = 4,
            items = listOf(
                BudgetFigures("budget.1", "Groceries", limit = 1_600.0, spent = 1_686.7, overMonths = 3),
                BudgetFigures("budget.2", "All spending", limit = 9_600.0, spent = 9_920.67, overMonths = 2),
            ),
        ),
        split = SalarySplit(
            month = "December",
            salary = 2_400.0,
            bills = 900.0,
            setAside = 240.0,
            investments = 100.0,
            spendingMoney = 1_160.0,
        ),
        planned = Planned(until = "Dec 31", outCount = 2, outTotal = 815.99, inCount = 0, inTotal = 0.0),
        loans = OpenLoans(owe = 3_200.0, oweCount = 1, owed = 0.0, owedCount = 0),
        balance = Balance(now = 8_450.0, monthlySpending = 1_826.78),
    )

    /** An answer to a question, as the page keeps it. */
    val Answer = SavedAnswer(
        facts = listOf(
            SavedFact(
                text = "Setting aside 40% of your salary is 960.00\u00A0EUR a month",
                notes = listOf("240.00\u00A0EUR a month now, 10.0%"),
            ),
            SavedFact(
                text = "That leaves 440.00\u00A0EUR of spending money a month",
                notes = listOf("1,160.00\u00A0EUR a month now"),
            ),
            SavedFact(
                text = "Groceries and shopping came to 559.62\u00A0EUR a month on average",
                notes = listOf("119.62\u00A0EUR more than 440.00\u00A0EUR"),
            ),
            SavedFact(text = "You saved 640.53\u00A0EUR a month on average", notes = listOf("28.4% of your income")),
        ),
        question = "What if I set aside 40% of my salary?",
        period = "Last 12 months",
        grouping = InsightsGrouping.Month.key,
        askedAt = Now.toInstant(ZoneOffset.UTC).toEpochMilli(),
        model = InsightsSettings.DefaultModel,
    )

    private fun bucket(month: Int, name: String, first: Int = 1, last: Int? = null, finished: Boolean): InsightsBucket {
        val start = LocalDate.of(2026, month, 1)
        return InsightsBucket(
            key = "2026-%02d".format(month),
            name = name,
            first = start.withDayOfMonth(first),
            last = last?.let(start::withDayOfMonth) ?: start.withDayOfMonth(start.lengthOfMonth()),
            finished = finished,
            // The month running is cut at today, as the period's last day.
            whole = first == 1 && last == null,
        )
    }
}
