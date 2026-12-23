package com.nivy.piechart

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/** November 2026's expenses and income, for the screenshots, each in a few categories and accounts. */
internal object PieChartSample {
    /** November 9, 2026, noon, in UTC. */
    val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))

    val Groceries = category("Groceries", Palette.Orange, "groceries", 1)
    val EatingOut = category("Eating out", Palette.Red, "restaurant", 2)
    val Transport = category("Transport", Palette.Blue, "transport", 3)
    val Bills = category("Bills", Palette.Green2, "bills", 4)

    val MainBank = account("Main Bank", Palette.Blue3, "bank", 1)
    val CreditCard = account("Credit Card", Palette.Purple1, null, 2)
    val Cash = account("Cash", Palette.Green, "cash", 3)

    val Salary = category("Salary", Palette.Green, "work", 5)
    val Freelance = category("Freelance", Palette.Blue3, "computer", 6)

    /** The month's expenses split by category, the toggle showing, against October's by the same day. */
    val State = PieChartStatisticState(
        transactionType = TransactionType.EXPENSE,
        period = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
        baseCurrency = "EUR",
        totalAmount = 1_250.0,
        categoryAmounts = persistentListOf(
            CategoryAmount(category = Groceries, amount = 520.0),
            CategoryAmount(category = EatingOut, amount = 380.0),
            CategoryAmount(category = Transport, amount = 230.0),
            CategoryAmount(category = Bills, amount = 120.0),
        ),
        accountIdFilterList = persistentListOf(),
        showCloseButtonOnly = false,
        choosePeriodModal = null,
        showBreakdownToggle = true,
        accountAmounts = persistentListOf(
            AccountAmount(account = MainBank, amount = 875.0),
            AccountAmount(account = CreditCard, amount = 250.0),
            AccountAmount(account = Cash, amount = 125.0),
        ),
        change = ChangeFromBefore(86.0, month = YearMonth.of(2026, 10), sameDay = LocalDate.of(2026, 10, 9)),
    )

    /** The month's income, some of it without a category. */
    val Income = State.copy(
        transactionType = TransactionType.INCOME,
        totalAmount = 3_045.0,
        categoryAmounts = persistentListOf(
            CategoryAmount(category = Salary, amount = 2_400.0),
            CategoryAmount(category = Freelance, amount = 600.0),
            CategoryAmount(category = null, amount = 45.0, isCategoryUnspecified = true),
        ),
        accountAmounts = persistentListOf(
            AccountAmount(account = MainBank, amount = 2_445.0),
            AccountAmount(account = CreditCard, amount = 600.0),
        ),
        change = ChangeFromBefore(-150.0, month = YearMonth.of(2026, 10), sameDay = LocalDate.of(2026, 10, 9)),
    )

    /** A month with nothing spent. */
    val NothingSpent = State.copy(
        totalAmount = 0.0,
        categoryAmounts = persistentListOf(),
        accountAmounts = persistentListOf(),
        showBreakdownToggle = false,
        change = null,
    )

    private fun category(name: String, color: Color, icon: String, n: Long) =
        previewCategory(name, color, icon, id = UUID(9L, n), orderNum = n.toDouble())

    private fun account(name: String, color: Color, icon: String?, n: Long) = Account(
        id = AccountId(UUID(1L, n)),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(color.toArgb()),
        icon = icon?.let(IconAsset::unsafe),
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = n.toDouble(),
    )
}
