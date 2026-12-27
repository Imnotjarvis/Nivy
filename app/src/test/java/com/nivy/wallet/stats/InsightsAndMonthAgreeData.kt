package com.nivy.wallet.stats

import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

// What InsightsAndMonthAgreeTest puts through Insights, the Balance page's month and Trends:
// the months of 2026 it looks at, the accounts and categories, and the transactions and budgets it
// builds, in euros, on November 15, 2026.

internal const val Tiny = 1e-9
internal const val HalfCent = 0.005
internal val Eur = AssetCode.unsafe("EUR")
internal val August = TimePeriod(month = Month.fromMonthValue(8), year = 2026)
internal val September = TimePeriod(month = Month.fromMonthValue(9), year = 2026)
internal val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
internal val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)

// The [n]th month of 2026.
internal fun monthOf(n: Int) = TimePeriod(month = Month.fromMonthValue(n), year = 2026)

// The months since August by their buckets' keys.
internal val Months = listOf("2026-08" to August, "2026-09" to September, "2026-10" to October, "2026-11" to November)

internal val Bank = account("Bank", n = 1, inBalance = true)
internal val Hidden = account("Savings box", n = 2, inBalance = false)

/** The bank's credit card: its statement closes with the month, and it charges on the 20th of the next. */
internal val Visa = CreditCard(
    id = CreditCardId(UUID(4L, 1L)),
    account = Bank.id,
    name = NotBlankTrimmedString.unsafe("Visa"),
    chargeDay = 20,
    statementClosingDay = null,
    creditLimit = null,
)

internal val Groceries = category("Groceries", n = 1)
internal val Transport = category("Transport", n = 2)
internal val EatingOut = category("Eating out", n = 3)

/** November 15, 2026, noon, in UTC: October is over. */
internal val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
internal val Now: Instant = FixedTime.utcNow()

internal fun account(name: String, n: Long, inBalance: Boolean) = Account(
    id = AccountId(UUID(1L, n)),
    name = NotBlankTrimmedString.unsafe(name),
    asset = Eur,
    color = ColorInt(0),
    icon = null,
    includeInBalance = inBalance,
    type = AccountType.BANK,
    archived = false,
    orderNum = n.toDouble(),
)

internal fun category(name: String, n: Long) = Category(
    id = CategoryId(UUID(2L, n)),
    name = NotBlankTrimmedString.unsafe(name),
    color = ColorInt(0),
    icon = null,
    orderNum = n.toDouble(),
)

// The [day] of 2026's [month], October unless another, at 1 PM unless another [hour], in UTC.
internal fun on(day: Int, month: Int = 10, hour: Int = 13): Instant =
    LocalDateTime.of(2026, month, day, hour, 0).toInstant(ZoneOffset.UTC)

internal fun expense(
    day: Int,
    amount: Double,
    account: Account = Bank,
    recurring: Boolean = false,
    loan: Boolean = false,
    month: Int = 10,
    hour: Int = 13,
    leftOut: Boolean = false,
    category: Category? = null,
    settled: Boolean = true,
    card: CreditCard? = null,
) = Expense(
    id = TransactionId(UUID.randomUUID()),
    title = null,
    description = null,
    category = category?.id,
    time = on(day, month, hour),
    settled = settled,
    metadata = Metadata.copy(
        recurringRuleId = if (recurring) UUID(8L, 8L) else null,
        loanId = if (loan) UUID(7L, 7L) else null,
        creditCard = card?.id,
        leftOut = leftOut,
    ),
    value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
    account = account.id,
)

// Paid, or [settled] false, planned for then and not paid yet.
internal fun income(day: Int, amount: Double, month: Int = 10, settled: Boolean = true) = Income(
    id = TransactionId(UUID.randomUUID()),
    title = null,
    description = null,
    category = null,
    time = on(day, month),
    settled = settled,
    metadata = Metadata,
    value = PositiveValue(PositiveDouble.unsafe(amount), Eur),
    account = Bank.id,
)

// A budget of [amount] a month for its [categories] and [accounts], every one where none.
internal fun budget(
    name: String,
    amount: Double,
    order: Double,
    categories: List<Category> = emptyList(),
    accounts: List<Account> = emptyList(),
) = Budget(
    id = BudgetId(UUID.randomUUID()),
    name = NotBlankTrimmedString.unsafe(name),
    amount = PositiveDouble.unsafe(amount),
    categories = categories.map { it.id },
    accounts = accounts.map { it.id },
    orderNum = order,
)

internal val Metadata = TransactionMetadata(
    recurringRuleId = null,
    paidForDateTime = null,
    loanRecordId = null,
    purchaseDateTime = null,
)
