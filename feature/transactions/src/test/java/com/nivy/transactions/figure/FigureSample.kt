package com.nivy.transactions.figure

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Category
import com.nivy.data.model.TransactionId
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.FigureScreen
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/** The pages of figures tapped on November 9th, 2026, from one spring's and one autumn's transactions. */
internal object FigureSample {
    val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))

    val Bank = previewAccount("Main Bank", color = Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(1L, 1L))
    private val Groceries = category("Groceries", Palette.Orange, "groceries", 1)
    private val EatingOut = category("Eating out", Palette.Green, "restaurant", 2)
    private val Shopping = category("Shopping", Palette.Purple1, "shopping", 3)
    private val Housing = category("Housing", Palette.Blue3, "house", 4)
    private val Bills = category("Bills", Palette.Orange2, "bills", 5)

    private val March = listOf(
        flow(30, 19, "Lidl", Groceries, 34.20),
        flow(30, 8, "Bar Roma", EatingOut, 3.50),
        flow(27, 21, "Trattoria", EatingOut, 38.00),
        flow(21, 15, null, Shopping, 64.90),
        flow(14, 16, "Laptop", Shopping, 1_240.00),
        flow(14, 9, "Bakery", Groceries, 6.40),
        flow(3, 9, "Rent", Housing, 550.00, recurring = true),
    )
    private val Autumn = listOf(
        flow(29, 18, "Bakery", Groceries, 11.80, month = 10),
        flow(12, 18, "Lidl", Groceries, 27.40, month = 9),
        flow(8, 18, "Lidl", Groceries, 19.50, month = 8),
    )

    val Expenses = screen(FigureKind.Expenses, "Expenses")
    val Income = screen(FigureKind.Income, "Income", period = "July 2026")
    val OneCategory = screen(FigureKind.Purchases, "Shopping", FigureCategories.Only(Shopping.id))
    val Average = screen(
        FigureKind.Purchases,
        "Groceries",
        FigureCategories.Only(Groceries.id),
        period = "Aug 1 - Oct 31",
        months = 3,
    )
    val Fixed = screen(FigureKind.Fixed, "Fixed", period = "November 2026")

    val ExpensesState = state(March)
    val OneCategoryState = state(March.filter { it.category == Shopping })
    val AverageState = state(Autumn)
    val FixedState = state(
        paid = listOf(flow(3, 9, "Rent", Housing, 550.00, recurring = true, month = 11)),
        planned = listOf(
            flow(14, 9, "Car insurance", Bills, 120.55, recurring = true, month = 11),
            flow(18, 9, "Electricity", Bills, 40.00, recurring = true, month = 11),
        ),
    )
    val EmptyState = state(emptyList())

    private fun screen(
        kind: FigureKind,
        title: String,
        categories: FigureCategories = FigureCategories.All,
        period: String = "March 2026",
        months: Int = 1,
    ) = FigureScreen(
        figure = Figure(
            kind = kind,
            range = ClosedTimeRange(
                from = LocalDate.of(2026, 3, 1).atStartOfDay().toInstant(ZoneOffset.UTC),
                to = LocalDate.of(2026, 3, 31).atTime(23, 59).toInstant(ZoneOffset.UTC),
            ),
            categories = categories,
        ),
        title = title,
        period = period,
        months = months,
    )

    private fun state(paid: List<Flow>, planned: List<Flow> = emptyList()) = FigureState(
        content = FigureContent(
            baseData = AppBaseData(
                baseCurrency = "EUR",
                accounts = persistentListOf(Bank),
                categories = persistentListOf(Groceries, EatingOut, Shopping, Housing, Bills),
            ),
            total = (paid + planned).sumOf { it.amount },
            count = (paid + planned).size,
            biggest = (paid + planned).maxByOrNull { it.amount },
            biggestKind = AmountKind.Spending,
            planned = planned.toImmutableList(),
            history = paid.groupBy { it.day }.flatMap { (day, ofDay) ->
                listOf(TransactionHistoryDateDivider(day, income = 0.0, expenses = ofDay.sumOf { it.amount })) +
                    ofDay.map { TransactionHistoryEntry(transaction(it)) }
            }.toImmutableList(),
        ),
        showAccountColors = false,
        compactTransactions = true,
    )

    private fun transaction(flow: Flow) = previewTransaction(
        type = TransactionType.EXPENSE,
        account = Bank,
        amount = flow.amount,
        time = flow.made.toInstant(ZoneOffset.UTC),
        title = flow.title,
        category = flow.category?.id,
        id = checkNotNull(flow.id).value,
    )

    private fun flow(
        day: Int,
        hour: Int,
        title: String?,
        category: Category,
        amount: Double,
        recurring: Boolean = false,
        month: Int = 3,
    ) = Flow(
        amount = amount,
        income = false,
        day = LocalDate.of(2026, month, day),
        made = LocalDateTime.of(2026, month, day, hour, 0),
        title = title,
        category = category,
        account = Bank,
        recurring = recurring,
        purchase = true,
        id = TransactionId(UUID.nameUUIDFromBytes("$month $day $hour".toByteArray())),
    )

    private fun category(name: String, color: Color, icon: String, n: Long) =
        previewCategory(name, color, icon, id = UUID(9L, n), orderNum = n.toDouble())
}
