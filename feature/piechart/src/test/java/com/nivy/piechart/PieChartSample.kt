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
import java.time.LocalDateTime
import java.util.UUID

/** November 2026's expenses, for the screenshots: four categories, paid from three accounts. */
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

    /** The month split by category, the toggle showing. */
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
        selectedCategory = null,
        accountIdFilterList = persistentListOf(),
        showCloseButtonOnly = false,
        choosePeriodModal = null,
        showBreakdownToggle = true,
        accountAmounts = persistentListOf(
            AccountAmount(account = MainBank, amount = 875.0),
            AccountAmount(account = CreditCard, amount = 250.0),
            AccountAmount(account = Cash, amount = 125.0),
        ),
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
