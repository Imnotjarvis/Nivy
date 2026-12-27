package com.nivy.balance

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.balance.detail.BudgetMonth
import com.nivy.balance.detail.CardCharges
import com.nivy.balance.detail.FreeToSpend
import com.nivy.balance.detail.Holding
import com.nivy.balance.detail.Holdings
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.Pace
import com.nivy.balance.detail.PastMonth
import com.nivy.balance.detail.Upcoming
import com.nivy.balance.detail.habits
import com.nivy.balance.detail.monthOutlook
import com.nivy.balance.detail.unusual
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.chart.chartPoints
import com.nivy.wallet.domain.pure.chart.chartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.forecast.lowestAhead
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.runway
import com.nivy.wallet.domain.pure.util.SizeEdgesInEuros
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random

/**
 * The Balance page on November 9th, 2026, a Monday, for its screenshots: nine days of a
 * month's purchases and the planned payments still to come, after a made-up year's, figured as the
 * screen figures them.
 */
internal object BalanceSample {
    /** November 9, 2026, noon, in UTC. */
    val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))

    private val Groceries = category("Groceries", Palette.Green2, "groceries", 1)
    private val EatingOut = category("Eating out", Palette.Orange, "restaurant", 2)
    private val Transport = category("Transport", Palette.Blue, "transport", 3)
    private val Shopping = category("Shopping", Palette.Purple1, "shopping", 4)
    private val Subscriptions = category("Subscriptions", Palette.Red, "music", 5)
    private val Leisure = category("Leisure", Palette.Yellow, "game", 6)
    private val Housing = category("Housing", Palette.Blue3, "house", 7)
    private val Bills = category("Bills", Palette.Orange2, "bills", 8)

    private val MainBank = account("Main Bank", Palette.Blue3, "bank", 1)
    private val Savings = account("Savings", Palette.Green, "safe", 2, AccountType.SAVINGS)
    private val Cash = account("Cash", Palette.Orange3, "cash", 3, AccountType.CASH)
    private val CreditCard = account("Credit Card", Palette.Purple1, null, 4, AccountType.CREDIT_CARD)

    private val Days = (1..30).map { LocalDate.of(2026, 11, it) }
    private val Today = Days[8]
    private const val Income = 1_650.0
    private const val TotalBudget = 1_700.0
    private const val StartBalance = 6_812.40

    // November's purchases by the 9th.
    private val Purchases = listOf(
        spend(1, 9, "Bar Roma", EatingOut, 3.80),
        spend(1, 18, "Lidl", Groceries, 18.50),
        spend(2, 7, "Spotify", Subscriptions, 10.99, recurring = true),
        spend(2, 8, "Bar Roma", EatingOut, 2.50),
        spend(2, 23, "Uber", Transport, 18.81, account = CreditCard),
        spend(4, 6, "Netflix", Subscriptions, 13.99, recurring = true, account = CreditCard),
        spend(4, 9, "Bar Roma", EatingOut, 3.20, account = Cash),
        spend(4, 12, "Bakery", Groceries, 6.36, account = Cash),
        spend(5, 17, "Home goods", Shopping, 130.30, account = CreditCard),
        spend(7, 11, "Lidl", Groceries, 24.60),
        spend(7, 20, "Trattoria", EatingOut, 58.40, account = CreditCard),
        spend(7, 22, "Bar Roma", EatingOut, 7.00, account = Cash),
        spend(8, 1, "Uber", Transport, 12.90, account = CreditCard),
        spend(8, 10, "Bakery", Groceries, 5.10, account = Cash),
        spend(8, 21, "Cinema", Leisure, 24.00),
        spend(9, 8, "Bar Roma", EatingOut, 2.80, account = Cash),
        spend(9, 19, "Lidl", Groceries, 9.60),
    )

    private val ComingUp = listOf(
        Upcoming(Days[9], "Gym", Leisure, MainBank, TransactionType.EXPENSE, -35.0),
        Upcoming(Days[13], "Car insurance", Bills, MainBank, TransactionType.EXPENSE, -120.55),
        Upcoming(Days[17], "Electricity", Bills, MainBank, TransactionType.EXPENSE, -40.0),
        Upcoming(Days[19], "Refund", Shopping, CreditCard, TransactionType.INCOME, 60.0),
        Upcoming(Days[24], "Rent", Housing, MainBank, TransactionType.EXPENSE, -550.0),
        Upcoming(Days[27], "Cloud storage", Subscriptions, CreditCard, TransactionType.EXPENSE, -2.99),
    )

    // January to October, the same every time: everyday purchases, bills and subscriptions, a sofa
    // in March, and more rides than lately.
    private val Past: List<Flow> = run {
        val random = Random(23)
        generateSequence(LocalDate.of(2026, 1, 1)) { it.plusDays(1) }
            .takeWhile { it.isBefore(Days.first()) }
            .flatMap { day ->
                val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
                buildList {
                    if (day.dayOfMonth == 2) add(spend(day, 7, "Spotify", Subscriptions, 10.99, recurring = true))
                    if (day.dayOfMonth == 4) add(spend(day, 6, "Netflix", Subscriptions, 13.99, recurring = true))
                    if (day.dayOfMonth == 10) add(spend(day, 8, "Gym", Leisure, 35.0, recurring = true))
                    if (day.dayOfMonth == 18) {
                        add(spend(day, 9, "Electricity", Bills, 40.0 + random.nextInt(30), recurring = true))
                    }
                    if (day.dayOfMonth == 25) add(spend(day, 9, "Rent", Housing, 550.0, recurring = true))
                    if (day.dayOfMonth == 28) add(spend(day, 3, "Cloud storage", Subscriptions, 2.99, recurring = true))
                    if (day == LocalDate.of(2026, 3, 21)) add(spend(day, 15, "Sofa", Shopping, 480.0))
                    if (random.nextInt(3) == 0) {
                        val title = if (random.nextBoolean()) "Lidl" else "Bakery"
                        add(spend(day, 18, title, Groceries, 6.0 + random.nextInt(30)))
                    }
                    if (!weekend && random.nextInt(100) < 35) {
                        add(spend(day, 8, "Bar Roma", EatingOut, 2.5 + random.nextInt(3)))
                    }
                    if (weekend && random.nextInt(100) < 18) {
                        add(spend(day, 20, "Trattoria", EatingOut, 22.0 + random.nextInt(30)))
                    }
                    if (random.nextInt(100) < 45) add(spend(day, 9, "Uber", Transport, 12.0 + random.nextInt(18)))
                    if (random.nextInt(12) == 0) add(spend(day, 16, "Home goods", Shopping, 20.0 + random.nextInt(90)))
                    if (day.dayOfWeek == DayOfWeek.FRIDAY && random.nextInt(3) == 0) {
                        add(spend(day, 21, "Cinema", Leisure, 12.0 + random.nextInt(12)))
                    }
                }
            }.toList()
    }

    // What October's purchases came to on each of its days.
    private val October = (1..31).map { day ->
        Past.filter { it.day == LocalDate.of(2026, 10, day) }.sumOf { it.amount }
    }

    // The everyday spending of each day from August to yesterday, which the outlook draws on.
    private val History: Map<LocalDate, Double> =
        generateSequence(LocalDate.of(2026, 8, 1)) { it.plusDays(1) }.takeWhile { it.isBefore(Today) }
            .associateWith { day -> (Past + Purchases).filter { it.day == day && !it.recurring }.sumOf { it.amount } }

    // Nothing apart for the cards: what they were used for is in [History], with the rest.
    private val NoCards = CardCharges(history = emptyMap(), known = emptyList())

    private val PastMonths = (1..10).map { month ->
        val inMonth = YearMonth.of(2026, month)
        val days = (1..inMonth.lengthOfMonth()).map(inMonth::atDay)
        PastMonth(days, Past.filter { YearMonth.from(it.day) == inMonth })
    }

    private val Detail: MonthDetail = run {
        val spentByDay = Days.map { day -> Purchases.filter { it.day == day }.sumOf { it.amount } }
        val balances = Days.indices.runningFold(StartBalance) { balance, index ->
            val day = Days[index]
            val paid = if (day.isAfter(Today)) 0.0 else -spentByDay[index] + if (index == 1) Income else 0.0
            balance + paid + ComingUp.filter { it.day == day }.sumOf { it.amount }
        }.drop(1)
        val spent = Purchases.sumOf { it.amount }
        val plannedExpenses = ComingUp.filter { it.type == TransactionType.EXPENSE }.map { -it.amount }
        val left = TotalBudget - spent - plannedExpenses.sum()
        val free = FreeToSpend(perDay = left / 21, daysLeft = 21, spent = spent, left = left)
        fun spentOn(category: Category) = Purchases.filter { it.category == category }.sumOf { it.amount }
        val elapsed = Days.take(9)
        val holdings = listOf(
            Holding(MainBank, 6_240.30),
            Holding(Savings, 2_500.0),
            Holding(Cash, 120.25),
            Holding(CreditCard, -751.0),
        )
        MonthDetail(
            range = wholeDays(Days),
            days = Days.toImmutableList(),
            step = ChartStep.Day,
            points = Days.toImmutableList(),
            today = Today,
            balances = balances.toImmutableList(),
            actualPoints = elapsed.size,
            sinceStart = balances[8] - StartBalance,
            lowest = lowestAhead(Days, balances, elapsed.size),
            freeToSpend = free,
            // A total budget, one with room left, and one gone over.
            budgets = listOf(
                BudgetMonth("Total", TotalBudget, spent),
                BudgetMonth("Eating out", 150.0, spentOn(EatingOut)),
                BudgetMonth("Groceries", 60.0, spentOn(Groceries)),
            ).toImmutableList(),
            comingUp = ComingUp.take(5).toImmutableList(),
            moreComingUp = ComingUp.size - 5,
            spentByPoint = spentByDay.toImmutableList(),
            spentKindByPoint = Days.map { AmountKind.Spending }.toImmutableList(),
            plannedDays = ComingUp.filter { it.type == TransactionType.EXPENSE }.map { it.day }.toImmutableSet(),
            pace = Pace(
                current = spentByDay.take(9).runningReduce(Double::plus).toImmutableList(),
                previous = October.runningReduce(Double::plus).toImmutableList(),
                previousMonth = Month.fromMonthValue(10),
                comparedTo = LocalDate.of(2026, 10, 9),
            ),
            habits = habits(
                spends = Purchases,
                elapsed = elapsed,
                trackedSince = null,
                income = Income,
                outgoing = spent,
                plannedFixed = plannedExpenses,
                previous = Past.filter { it.day.monthValue == 10 && it.day.dayOfMonth <= 9 }
                    .groupBy { it.category }
                    .mapValues { (_, inCategory) -> inCategory.sumOf { it.amount } },
                edges = SizeEdgesInEuros,
            ),
            holdings = Holdings(
                assets = holdings.filter { it.amount > 0 }.toImmutableList(),
                debts = holdings.filter { it.amount < 0 }.toImmutableList(),
                balance = holdings.sumOf { it.amount },
            ),
            runway = runway(
                balance = holdings.sumOf { it.amount },
                monthlySpending = (8..10).map { month ->
                    Past.filter { it.day.monthValue == month }.sumOf { it.amount }
                },
            ),
            outlook = monthOutlook(
                days = Days,
                actualDays = elapsed.size,
                balances = balances,
                spentSoFar = spent,
                planned = (elapsed.size - 1 until Days.size).map { index ->
                    ComingUp.filter { it.type == TransactionType.EXPENSE && !it.day.isAfter(Days[index]) }
                        .filter { it.day.isAfter(Today) }
                        .sumOf { -it.amount }
                },
                history = History,
                free = free,
                random = Random(Today.toEpochDay()),
                cards = NoCards,
            ),
            unusual = unusual(Purchases, elapsed.size, PastMonths, atLeast = 10.0),
        )
    }

    val State = BalanceState(
        period = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
        contentPeriod = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
        baseCurrencyCode = "EUR",
        currentBalance = Detail.balances[8],
        plannedPaymentsAmount = ComingUp.sumOf { it.amount },
        balanceAfterPlannedPayments = Detail.balances.last(),
        plannedBy = Days.last(),
        detail = Detail,
    )

    /** October as the screen has it on November 9th, over: its 31 days, and its pace after September's 30. */
    val FinishedOctober: MonthDetail = run {
        val days = October.indices.map { LocalDate.of(2026, 10, it + 1) }
        val spends = Past.filter { it.day in days }
        val september = (1..30).map { day ->
            Past.filter { it.day == LocalDate.of(2026, 9, day) }.sumOf { it.amount }
        }
        range(days.first(), days.last()).copy(
            today = null,
            plannedDays = persistentSetOf(),
            pace = Pace(
                current = October.runningReduce(Double::plus).toImmutableList(),
                previous = september.runningReduce(Double::plus).toImmutableList(),
                previousMonth = Month.fromMonthValue(9),
                // Over, against all of September.
                comparedTo = LocalDate.of(2026, 9, 30),
            ),
            habits = habits(
                spends = spends,
                elapsed = days,
                trackedSince = null,
                income = Income,
                outgoing = spends.sumOf { it.amount },
                plannedFixed = emptyList(),
                previous = emptyMap(),
                edges = SizeEdgesInEuros,
            ),
        )
    }

    /**
     * The detail of the days from [first] to [last], a range with November 9th in it, a step at a
     * time as the screen steps it: the balance back from today's, by the purchases and the salaries
     * since, and on by what's coming up. Nothing to spend and no budgets, as for any range.
     */
    fun range(first: LocalDate, last: LocalDate): MonthDetail {
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
        val step = chartStep(first..last)
        val points = chartPoints(first..last, step)
        val closing = points.indices.map { points.getOrNull(it + 1)?.minusDays(1) ?: last }
        val actual = points.count { it <= Today }
        val spends = (Past + Purchases).filter { it.day in first..Today }
        val balances = closing.map { day ->
            if (day < Today) {
                val since = (day.plusDays(1)..Today)
                val salaries = generateSequence(day.plusDays(1)) { it.plusDays(1) }
                    .takeWhile { it <= Today }
                    .count { it.dayOfMonth == 2 }
                Detail.balances[8] + spends.filter { it.day in since }.sumOf { it.amount } - Income * salaries
            } else {
                Detail.balances[8] + ComingUp.filter { it.day in Today.plusDays(1)..day }.sumOf { it.amount }
            }
        }
        val elapsed = days.filter { it <= Today }
        return Detail.copy(
            range = wholeDays(days),
            days = days.toImmutableList(),
            step = step,
            points = points.toImmutableList(),
            balances = balances.toImmutableList(),
            actualPoints = actual,
            sinceStart = null,
            lowest = lowestAhead(closing, balances, actual),
            freeToSpend = null,
            budgets = persistentListOf(),
            spentByPoint = points.indices.map { index ->
                val inPoint = spends.filter { it.day in points[index]..closing[index] }
                if (index < actual) inPoint.sumOf { it.amount } else 0.0
            }.toImmutableList(),
            spentKindByPoint = points.map { AmountKind.Spending }.toImmutableList(),
            pace = null,
            habits = habits(
                spends = spends,
                elapsed = elapsed,
                trackedSince = null,
                income = Income * elapsed.count { it.dayOfMonth == 2 },
                outgoing = spends.sumOf { it.amount },
                plannedFixed = emptyList(),
                previous = emptyMap(),
                edges = SizeEdgesInEuros,
            ),
            outlook = null,
            unusual = null,
        )
    }

    /**
     * The sample month with a salary of [amount] planned on [day]: the balance as planned rises by
     * it from that day on, and the likely balances with it, drawn again from the same history and
     * the same runs. The spending ahead doesn't move with a salary: the sample's own stays.
     */
    fun salaryOn(day: LocalDate, amount: Double): MonthDetail {
        val balances = Detail.balances.mapIndexed { index, balance ->
            if (Days[index] < day) balance else balance + amount
        }
        val drawn = checkNotNull(
            monthOutlook(
                days = Days,
                actualDays = Detail.actualPoints,
                balances = balances,
                spentSoFar = 0.0,
                planned = List(Days.size - Detail.actualPoints + 1) { 0.0 },
                history = History,
                free = null,
                random = Random(Today.toEpochDay()),
                cards = NoCards,
            )
        )
        return Detail.copy(
            balances = balances.toImmutableList(),
            lowest = lowestAhead(Days, balances, Detail.actualPoints),
            outlook = Detail.outlook?.copy(balances = drawn.balances, lowest = drawn.lowest),
        )
    }

    private fun spend(
        day: Int,
        hour: Int,
        title: String,
        category: Category,
        amount: Double,
        recurring: Boolean = false,
        account: Account = MainBank,
    ) = spend(LocalDate.of(2026, 11, day), hour, title, category, amount, recurring, account)

    private fun spend(
        day: LocalDate,
        hour: Int,
        title: String,
        category: Category,
        amount: Double,
        recurring: Boolean = false,
        account: Account = MainBank,
    ) = Flow(
        amount = amount,
        income = false,
        day = day,
        made = day.atTime(hour, 0),
        title = title,
        category = category,
        account = account,
        recurring = recurring,
        purchase = true,
        id = TransactionId(UUID.nameUUIDFromBytes("$title $day".toByteArray())),
    )

    // From the first of the [days]' start to the last one's end, in UTC.
    private fun wholeDays(days: List<LocalDate>) = ClosedTimeRange(
        from = days.first().atStartOfDay().toInstant(ZoneOffset.UTC),
        to = days.last().atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC),
    )

    private fun category(name: String, color: Color, icon: String, n: Long) =
        previewCategory(name, color, icon, id = UUID(9L, n), orderNum = n.toDouble())

    private fun account(name: String, color: Color, icon: String?, n: Long, type: AccountType = AccountType.BANK) =
        Account(
            id = AccountId(UUID(1L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(color.toArgb()),
            icon = icon?.let(IconAsset::unsafe),
            includeInBalance = true,
            type = type,
            archived = false,
            orderNum = n.toDouble(),
        )
}
