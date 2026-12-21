package com.nivy.transactions.insights

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDayEntry
import com.nivy.transactions.NextDayKind
import com.nivy.transactions.NextDays
import com.nivy.transactions.nextDays
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/**
 * What the account page lends an answer to a question asked on December 9, 2026, at noon: Main Bank's
 * next days, as they are and as they might be, and Broker's value since June. The page's own tests read
 * them too.
 */
internal object LentSample {
    /** December 9, 2026, noon, in UTC: when it's asked. */
    val Asked = FixedTimeProvider(LocalDateTime.of(2026, 12, 9, 12, 0))

    /** Five days after it's asked, when the answer is read again. */
    val Later = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 9, 0))

    /** A payment in, planned for a week ago and not made. */
    val Refund = planned(dec(2), "Refund", 60.0, TransactionType.INCOME)

    /** What's scheduled on Main Bank: Visa charges four purchases on the 15th. */
    val Scheduled = listOf(
        planned(dec(10), "Electricity", -80.0),
        planned(dec(12), "Salary", 1_800.0, TransactionType.INCOME),
        NextDayEntry(dec(15), -340.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(4)),
        planned(dec(20), "Phone", -25.0),
        planned(jan(1), "Rent", -650.0),
        planned(jan(5), "Gym", -40.0),
    )

    // Money put in today, for what's due tomorrow.
    private val TopUp = NextDayEntry(
        dec(9),
        40.0,
        "Top-up",
        TransactionType.TRANSFER,
        NextDayKind.Transfer("Savings", out = false),
    )

    /** With 50 EUR in it, Electricity takes it below zero tomorrow. */
    val BelowTomorrow = ahead(50.0, Scheduled)

    /** Kept above zero by a transfer in today, with a refund that's overdue and not counted. */
    val KeptAbove = ahead(50.0, listOf(TopUp) + Scheduled, overdue = listOf(Refund))

    /** With 30 EUR in it, insurance takes it below zero today, and Electricity further down tomorrow. */
    val BelowToday = ahead(30.0, listOf(planned(dec(9), "Insurance", -50.0)) + Scheduled)

    /** Broker from June to November: money put in three times, and a value that dips once on the way up. */
    val BrokerMonths = listOf(
        MonthValue(YearMonth.of(2026, 6), value = 5_000.0, invested = 5_000.0),
        MonthValue(YearMonth.of(2026, 7), value = 5_240.0, invested = 5_000.0),
        MonthValue(YearMonth.of(2026, 8), value = 6_180.0, invested = 6_000.0),
        MonthValue(YearMonth.of(2026, 9), value = 5_910.0, invested = 6_000.0),
        MonthValue(YearMonth.of(2026, 10), value = 7_350.0, invested = 7_000.0),
        MonthValue(YearMonth.of(2026, 11), value = 7_820.0, invested = 7_000.0),
    )

    /** An account's next days from today, with its [balance] now in this [currency]. */
    fun ahead(
        balance: Double,
        scheduled: List<NextDayEntry>,
        overdue: List<NextDayEntry> = emptyList(),
        currency: String = "EUR",
    ): NextDays = checkNotNull(nextDays(currency, Asked.localDateNow(), balance, scheduled, overdue))

    /** What's planned on a [day]: an [amount] in, above zero, or out. */
    fun planned(day: LocalDate, title: String, amount: Double, type: TransactionType = TransactionType.EXPENSE) =
        NextDayEntry(day, amount, title, type, NextDayKind.Planned)

    /** An account of a [type], in this [currency]. */
    fun account(name: String, currency: String = "EUR", type: AccountType = AccountType.BANK) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe(currency),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = type,
        archived = false,
        orderNum = 0.0,
    )

    /** A day of December 2026. */
    fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    /** A day of January 2027. */
    fun jan(day: Int): LocalDate = LocalDate.of(2027, 1, day)
}
