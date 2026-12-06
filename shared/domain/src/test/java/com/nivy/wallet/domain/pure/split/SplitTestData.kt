package com.nivy.wallet.domain.pure.split

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.wallet.domain.pure.spending.Flow
import java.time.LocalDate
import java.util.UUID

// What the split's tests share: the accounts and categories of the user's sample month, November
// 2026 seen on the 15th, and builders of its flows.

const val Cent = 0.01

val November: List<LocalDate> = (1..30).map { LocalDate.of(2026, 11, it) }
val Today: LocalDate = LocalDate.of(2026, 11, 15)

val MainBank = account("Main Bank", n = 1)
val Card = account("Card", n = 2, type = AccountType.CREDIT_CARD)
val Broker = account("Broker", n = 3, type = AccountType.INVESTMENT)
val Pension = account("Pension", n = 4, type = AccountType.INVESTMENT)
val SavingsBox = account("Savings box", n = 5, inBalance = false)
val Dollars = account("Dollars", n = 6, currency = "USD")
val Pesos = account("Pesos", n = 7, currency = "MXN")

val Groceries = category("Groceries", n = 1)
val EatingOut = category("Eating out", n = 2)
val Leisure = category("Leisure", n = 3)
val Transport = category("Transport", n = 4)
val Housing = category("Housing", n = 5)
val Utilities = category("Utilities", n = 6)

fun account(
    name: String,
    n: Long,
    currency: String = "EUR",
    type: AccountType = AccountType.BANK,
    inBalance: Boolean = true,
) = Account(
    id = AccountId(UUID(1L, n)),
    name = NotBlankTrimmedString.unsafe(name),
    asset = AssetCode.unsafe(currency),
    color = ColorInt(0),
    icon = null,
    includeInBalance = inBalance,
    type = type,
    archived = false,
    orderNum = n.toDouble(),
)

fun category(name: String, n: Long) = Category(
    id = CategoryId(UUID(2L, n)),
    name = NotBlankTrimmedString.unsafe(name),
    color = ColorInt(n.toInt()),
    icon = null,
    orderNum = n.toDouble(),
)

/** A purchase made by choice on November's [day]. */
fun chosen(day: Int, amount: Double, category: Category?, account: Account = MainBank) =
    flow(day, amount, category = category, account = account)

/** A planned payment's bill on November's [day]. */
fun bill(day: Int, amount: Double, title: String?, category: Category? = Utilities, account: Account = MainBank) =
    flow(day, amount, title = title, category = category, account = account, recurring = true)

fun flow(
    day: Int,
    amount: Double,
    title: String? = null,
    category: Category? = null,
    account: Account? = MainBank,
    recurring: Boolean = false,
    loan: Boolean = false,
    income: Boolean = false,
) = Flow(
    amount = amount,
    income = income,
    day = LocalDate.of(2026, 11, day),
    made = LocalDate.of(2026, 11, day).atTime(9, 0),
    title = title,
    category = category,
    account = account,
    recurring = recurring,
    purchase = !income && !loan,
)
