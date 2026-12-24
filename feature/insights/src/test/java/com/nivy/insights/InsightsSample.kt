package com.nivy.insights

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedTurn
import com.nivy.data.model.primitive.ColorInt
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.insights.AccountCounts
import com.nivy.domain.usecase.insights.Balance
import com.nivy.domain.usecase.insights.BalanceAhead
import com.nivy.domain.usecase.insights.BiggestPurchase
import com.nivy.domain.usecase.insights.BucketHabits
import com.nivy.domain.usecase.insights.BudgetFigures
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.Habits
import com.nivy.domain.usecase.insights.InsightsBucket
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.domain.usecase.insights.LowestBalance
import com.nivy.domain.usecase.insights.MonthsOver
import com.nivy.domain.usecase.insights.OpenLoans
import com.nivy.domain.usecase.insights.Planned
import com.nivy.domain.usecase.insights.SalarySplit
import com.nivy.domain.usecase.insights.SameDayLastMonth
import com.nivy.domain.usecase.insights.ShiftFigures
import com.nivy.domain.usecase.insights.ShiftMonths
import com.nivy.domain.usecase.insights.Shifts
import com.nivy.domain.usecase.insights.SoFar
import com.nivy.insights.answer.item
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.replyOf
import com.nivy.insights.answer.sentence
import com.nivy.insights.scene.readingOf
import com.nivy.wallet.domain.pure.spending.runway
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Insights' figures for tests: the last 12 months on Dec 17, 2026, tracked since Jul 10, a total a
 * month, July only partly in the period, December running, months starting on the 1st. 3 of the 4
 * accounts are in the balance, the other one spent nothing, and every amount has an exchange rate.
 * A month's spending is its fixed spending and its spending by choice, and in December a loan's
 * 110.00 paid back too. Nothing is charged later. Without 6 full months tracked before December,
 * there are no changes over the months.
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
        monthStartDay = 1,
        period = Period,
        grouping = InsightsGrouping.Month,
        buckets = Months,
        income = listOf(1_600.0, 2_400.0, 2_650.0, 2_400.0, 2_400.0, 2_400.0),
        spending = listOf(1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
        // November's rise is all by choice: 3 more purchases, and bigger ones.
        bucketHabits = BucketHabits(
            purchases = listOf(30, 68, 58, 59, 62, 24),
            typical = listOf(12.8, 14.9, 13.75, 14.2, 16.5, 14.1),
            fixed = listOf(750.0, 810.0, 810.0, 810.0, 810.0, 810.0),
            chosen = listOf(370.4, 1_072.32, 842.57, 919.56, 1_232.66, 573.16),
        ),
        categories = listOf(
            category("c.1", "Rent", Palette.Blue2Dark, listOf(750.0, 750.0, 750.0, 750.0, 750.0, 750.0)),
            category("c.2", "Groceries", Palette.Green2, listOf(210.5, 321.4, 298.1, 334.2, 332.5, 190.0)),
            category("c.3", "Shopping", Palette.Orange2, listOf(60.0, 230.0, 145.75, 281.0, 425.0, 120.0)),
        ),
        habits = Habits(
            purchases = 301,
            purchasesAverage = 61.75,
            typical = 14.5,
            weekendShare = 0.4123,
            busiest = "Saturday",
            trackedDays = 161,
            noSpendDays = 23,
            fixed = 4_800.0,
            chosen = 5_010.67,
            biggest = BiggestPurchase(amount = 289.0, category = "Shopping", day = "Nov 28"),
        ),
        // Groceries' spending each month is its category's, all spending's is the spending. Each
        // budget allows its amount a month for the period's 4 full months, 22 days of July's 31 and
        // 17 of December's: 1,577.42 and 9,464.52. Groceries went over in August, October and
        // November, all spending in August and November.
        budgets = Budgets(
            months = 4,
            items = listOf(
                BudgetFigures(
                    id = "budget.1",
                    name = "Groceries",
                    amount = 300.0,
                    limit = 1_577.42,
                    spent = 1_686.7,
                    overMonths = 3,
                    byBucket = listOf(210.5, 321.4, 298.1, 334.2, 332.5, 190.0),
                ),
                BudgetFigures(
                    id = "budget.2",
                    name = "All spending",
                    amount = 1_800.0,
                    limit = 9_464.52,
                    spent = 9_920.67,
                    overMonths = 2,
                    byBucket = listOf(1_120.4, 1_882.32, 1_652.57, 1_729.56, 2_042.66, 1_493.16),
                ),
            ),
        ),
        accounts = AccountCounts(inBalance = 3, all = 4),
        missingRates = null,
        // December's purchases by the 17th, its spending less a loan's repayment, against November's.
        soFar = SoFar(
            first = LocalDate.of(2026, 12, 1),
            last = Today,
            spent = 1_383.16,
            lastMonth = SameDayLastMonth(
                first = LocalDate.of(2026, 11, 1),
                day = LocalDate.of(2026, 11, 17),
                dayName = "Nov 17",
                spent = 1_268.4,
            ),
        ),
        shifts = null,
        // December's bills are the 810.00 paid and a 90.00 bill still due; what's spent of the
        // spending money is its spending by choice, which leaves 41.92 a day for the 14 days left.
        split = SalarySplit(
            month = "December",
            salary = 2_400.0,
            bills = 900.0,
            setAside = 240.0,
            investments = 100.0,
            spendingMoney = 1_160.0,
            spent = 573.16,
            chargedLater = 0.0,
            over = null,
            left = 586.84,
            daysLeft = 14,
            leftADay = 41.92,
        ),
        // The 90.00 bill, due on Dec 20, and a 725.99 loan repayment, due on Dec 28, which isn't a bill.
        planned = Planned(until = "Dec 31", outCount = 2, outTotal = 815.99, inCount = 0, inTotal = 0.0),
        // The balance less the bill from Dec 20 and the repayment from Dec 28, the lowest it goes.
        ahead = BalanceAhead(until = "Dec 31", end = 7_634.01, lowest = LowestBalance(7_634.01, "Dec 28")),
        loans = OpenLoans(owe = 3_200.0, oweCount = 1, owed = 0.0, owedCount = 0),
        // How long the balance lasts at November's, October's and September's spending.
        balance = Balance(now = 8_450.0, runway = runway(8_450.0, listOf(2_042.66, 1_729.56, 1_652.57))),
    )

    /**
     * The changes over the months a period chosen from Jul 10 has, tracked since March: the 6 full
     * months before December, September to November against June to August.
     */
    val SixFullMonths = Shifts(
        before = ShiftMonths(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 8, 31), "June to August"),
        after = ShiftMonths(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 30), "September to November"),
        items = listOf(
            shift("Shopping", before = 187.5, after = 283.92),
            shift("Eating out", before = 140.0, after = 96.67),
            shift("Gym", before = 0.0, after = 35.0),
            shift("Groceries", before = 312.43, after = 321.6),
            shift("Transport", before = 62.0, after = 58.0),
        ),
    )

    /**
     * December's split where November went 100.00 over its spending money, which takes the 586.84 left
     * to 486.84, 34.77 a day for the 14 days left.
     */
    val SplitAfterOver = checkNotNull(Payload.split).copy(
        over = MonthsOver(
            amount = 100.0,
            first = YearMonth.of(2026, 11),
            last = YearMonth.of(2026, 11),
            name = "November",
        ),
        left = 486.84,
        leftADay = 34.77,
    )

    /** The question [Answer] answers. */
    const val Question = "What if I set aside 40% of my salary?"

    /**
     * The answer to [Question], as the page keeps it: a reply as a model writes it, its panels Nivy's own, each
     * number a placeholder, read as the page reads any, so each figure is the one [Payload]
     * works out to: what 40% would leave short, what that rests on, the salary split with 40% set
     * aside, its words left to Nivy, as the prompt asks, and what's saved a month against 40% of the
     * salary. `SampleAnswersTest` checks them against figures worked out by hand.
     */
    val Answer: SavedTurn get() = answered(Question, replyOf(AnswerSentences, AnswerPanels))

    /** [Answer] as far as its first [sentences], as the model writes on. */
    fun answerSoFar(sentences: Int): SavedTurn = answered(Question, replyOf(AnswerSentences.take(sentences)))

    /** The question [SpendingAnswer] answers. */
    const val SpendingQuestion = "Why did spending rise in November?"

    /**
     * The answer to [SpendingQuestion], read as [Answer] is: what drove the rise, then spending month by
     * month, what changed, where November's spending went, purchases by choice in tiles, the budgets in
     * November, and the biggest purchase, a finding on its own.
     */
    val SpendingAnswer: SavedTurn get() = answered(SpendingQuestion, replyOf(SpendingSentences, SpendingPanels))

    /** The question [MonthsAnswer] answers. */
    const val MonthsQuestion = "How did this year go?"

    /**
     * The answer to [MonthsQuestion], read as [Answer] is: what was saved, then a panel of each kind
     * drawn over the months from their own figures, income beside spending, what was saved, the share of
     * it, fixed and flexible spending, groceries against their budget, and income and spending added up.
     */
    val MonthsAnswer: SavedTurn get() = answered(MonthsQuestion, replyOf(MonthsSentences, MonthsPanels))

    /** A [question] as the page asks it at [Now], with nothing of its answer yet; null for an overview. */
    fun asked(question: String?) = SavedTurn(
        question = question,
        period = "Last 12 months",
        askedAt = Now.toInstant(ZoneOffset.UTC).toEpochMilli(),
        model = InsightsSettings.DefaultModel,
    )

    // The answer to a [question], as the page keeps it: the [reply] a model writes, read over [Payload].
    private fun answered(question: String, reply: String): SavedTurn =
        runBlocking { checkNotNull(readingOf(asked(question)).read(reply, over = true).turn) }

    // The answers' sentences, as a model writes them: the answer itself, then what it rests on.
    private val AnswerSentences: List<JsonObject>
        get() = listOf(
            sentence(
                "You'd be {calc:c.2.avg+c.3.avg-($SpendingMoney)} a month short for groceries and shopping",
                AnswerRole.Answer,
            ),
            sentence("Setting aside {calc:split.salary*0.4} leaves {calc:$SpendingMoney} of spending money a month"),
            sentence("Groceries and shopping take {calc:c.2.avg+c.3.avg} a month on average"),
            sentence(
                "Setting aside up to " +
                    "{calcPct:(split.salary-split.bills-split.investments-c.2.avg-c.3.avg)/split.salary} " +
                    "would still cover them",
            ),
        )

    private val SpendingSentences: List<JsonObject>
        get() = listOf(
            sentence(
                "All of {2026-11}'s {calc:spending.2026-11-spending.2026-10} rise was spending by choice",
                AnswerRole.Answer,
            ),
            sentence(
                "{change.1.name} made up {change.1.share} of it, up {calc:c.3.2026-11-c.3.2026-10} from {2026-10}",
            ),
            sentence("You made {purchases.2026-11} purchases by choice, {purchases.2026-10} the month before"),
            sentence("Fixed spending stayed at {fixed.2026-11}"),
        )

    private val MonthsSentences: List<JsonObject>
        get() = listOf(
            sentence("You saved {savedShare.total} of your income since {2026-07}", AnswerRole.Answer),
            sentence("{income.total} came in and {spending.total} was spent"),
            sentence("Spending came to {spending.avg} a month over the {buckets.finished} finished months"),
        )

    // The panels of the answer to [Question]: the split at the share asked, and what's saved against it.
    private val AnswerPanels: List<JsonObject>
        get() = listOf(
            panel(kind = "split", rate = 0.4),
            panel(
                kind = "progress",
                title = "Saved against 40% of the salary",
                finding = "You saved {calcPct:saved.avg/(split.salary*0.4)} of what 40% of your salary comes to",
                notes = listOf("On average over the {buckets.finished} finished months"),
                items = listOf(item("Saved a month on average", "{saved.avg}")),
                against = "{calc:split.salary*0.4}",
            ),
        )

    // A panel of each kind it shows, the finding's without a title.
    private val SpendingPanels: List<JsonObject>
        get() = listOf(
            panel(
                kind = "bars",
                title = "Spending by month",
                finding = "Spending was highest in {2026-11}, at {spending.2026-11}",
                notes = listOf("{spending.avg} a month on average over the {buckets.finished} finished months"),
                series = listOf("spending"),
                highlight = "2026-11",
            ),
            panel(
                kind = "rows",
                title = "What changed from {2026-10} to {2026-11}",
                finding = "Spending by choice rose as much as spending did",
                items = listOf(
                    item("Spending by choice", "{calc:chosen.2026-11-chosen.2026-10}", "{chosen.2026-11} in {2026-11}"),
                    item(
                        "{change.1.name}",
                        "{calc:change.1.now-change.1.was}",
                        "{change.1.share} of the rise in spending",
                    ),
                    item("Fixed spending", "{calc:fixed.2026-11-fixed.2026-10}", "{fixed.2026-11} in {2026-11}"),
                ),
            ),
            panel(
                kind = "shares",
                title = "Where {2026-11}'s spending went",
                finding = "{change.1.name} took {calcPct:c.3.2026-11/spending.2026-11} of spending in {2026-11}",
                items = listOf(
                    item("Rent", "{c.1.2026-11}"),
                    item("Shopping", "{c.3.2026-11}"),
                    item("Groceries", "{c.2.2026-11}"),
                ),
                highlight = "{c.3.2026-11}",
                against = "{spending.2026-11}",
            ),
            panel(
                kind = "tiles",
                title = "Purchases by choice in {2026-11}",
                finding = "The typical purchase rose from {typical.2026-10} to {typical.2026-11}",
                items = listOf(
                    item("Purchases", "{purchases.2026-11}", "{purchases.2026-10} in {2026-10}"),
                    item("Typical purchase", "{typical.2026-11}", "{typical.2026-10} in {2026-10}"),
                ),
            ),
            panel(
                kind = "budgets",
                title = "Budgets",
                finding = "Both budgets went over in {2026-11}",
                notes = listOf("Groceries went over in {budget.1.overMonths} of the {budgets.months} finished months"),
                series = listOf("budget.1", "budget.2"),
                highlight = "2026-11",
            ),
            panel(
                kind = "finding",
                finding = "The biggest purchase by choice was {habits.biggest}, on {habits.biggest.day}",
                notes = listOf("In {habits.biggest.category}"),
            ),
        )

    // The 6 kinds drawn over the months.
    private val MonthsPanels: List<JsonObject>
        get() = listOf(
            panel(
                kind = "pairedBars",
                title = "Income and expenses by month",
                finding = "{2026-09} left the most, {saved.2026-09}",
                notes = listOf("{income.2026-09} in, {spending.2026-09} out"),
                highlight = "2026-09",
            ),
            panel(
                kind = "savedBars",
                title = "Saved each month",
                finding = "{2026-11} saved the least, {saved.2026-11}",
                notes = listOf("{savedShare.2026-11} of its income"),
                highlight = "2026-11",
            ),
            panel(
                kind = "rateLine",
                title = "Share of income saved",
                finding = "{savedShare.2026-09} of {2026-09}'s income was saved",
                highlight = "2026-09",
            ),
            panel(
                kind = "stackedBars",
                title = "Fixed and flexible",
                finding = "Flexible spending was highest in {2026-11}, {chosen.2026-11}",
                series = listOf("fixed", "chosen"),
                highlight = "2026-11",
            ),
            panel(
                kind = "budgetTrack",
                title = "Groceries against their budget",
                finding = "Over {budget.1.amount} in {budget.1.overMonths} of the {budgets.months} finished months",
                notes = listOf("{budget.1.2026-10} in {2026-10}, the most"),
                series = listOf("budget.1"),
            ),
            panel(
                kind = "addedUp",
                title = "Added up since {2026-07}",
                finding = "{saved.total} more in than out so far",
            ),
        )

    // The spending money 40% set aside leaves: the salary less bills, investments and the 40%.
    private const val SpendingMoney = "split.salary-split.bills-split.investments-split.salary*0.4"

    private fun category(id: String, name: String, color: Color, values: List<Double>) =
        CategorySpending(id, name, values, ColorInt(color.toArgb()))

    // A category's spending a month before and after, and the change, a share of before, where there was any.
    private fun shift(name: String, before: Double, after: Double) =
        ShiftFigures(name, before, after, change = if (before > 0) (after - before) / before else null)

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
