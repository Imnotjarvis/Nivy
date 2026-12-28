package com.nivy.widget.balance

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.WidgetTextSize
import com.nivy.widget.look.WidgetWeight

/** What the widget says in a month in the middle of December, unless another month or other amounts. */
internal fun wordsIn(
    month: SampleMonth = SampleMonth.December,
    amounts: SampleAmounts = SampleAmounts.Usual,
    lines: List<MonthLine> = listOf(
        MonthLine("Cashflow: +1,212.35${NoBreakSpace}EUR", Tone.Income),
        MonthLine("Left a day: 34.72${NoBreakSpace}EUR", Tone.Text),
    ),
) = WidgetWords.Open(
    balanceLabel = "Active balance",
    balance = WidgetMoney(amounts.balance, amounts.code),
    month = month.title.replace("+", "$NoBreakSpace"),
    incomeLabel = "Income",
    income = WidgetMoney(amounts.income, amounts.code),
    expensesLabel = "Expenses",
    expenses = WidgetMoney(amounts.expenses, amounts.code),
    spent = SpentWords(
        label = "Spent ${month.inSentence.replace("+", "$NoBreakSpace")}",
        shortLabel = "Spent ${month.short.replace("+", "$NoBreakSpace")}",
        onOneLine = listOf(
            Piece("Spent ", Tone.Gray),
            Piece("${amounts.expenses} ${amounts.code}", weight = WidgetWeight.Medium),
            Piece(" ${month.short.replace("+", " ")}", Tone.Gray),
        ),
        onTwoLines = listOf(
            listOf(
                Piece("Spent ", Tone.Gray),
                Piece("${amounts.expenses} ${amounts.code}", weight = WidgetWeight.Medium),
            ),
            listOf(Piece(month.inSentence.replace("+", " "), Tone.Gray)),
        ),
    ),
    monthLines = lines,
    addExpense = "Add expense",
    expense = "Expense",
    incomeButton = "Income",
)

/** A month as the widget names it, a + where a line isn't broken. */
internal enum class SampleMonth(val title: String, val inSentence: String, val short: String) {
    December("December", "in December", "in Dec"),
    From25th("Nov+25+- Dec+24", "since Nov+25", "since Nov+25"),
    FromTheYearBefore("Dec+25,+2026+- Jan+24,+2027", "since Dec+25,+2026", "since Dec+25"),
}

/** The balance, the income and the expenses, as written. */
internal enum class SampleAmounts(val balance: String, val income: String, val expenses: String, val code: String) {
    Usual("4,812.35", "2,400.00", "1,187.65", "EUR"),
    Large("12,345.67", "99,999.99", "9,999.99", "EUR"),
    BelowZero("-99,999.99", "0.00", "99,999.99", "EUR"),
    Crypto("1,234.056789", "0.5", "0.123456789", "BTC"),
    Hidden("****", "****", "****", "EUR"),

    /** In the one currency whose code ends in a letter that reaches under its line. */
    Quetzals("4,812.35", "2,400.00", "1,187.65", "GTQ"),
}

/** The app's font at the phone's [fontScale]: each character is 0.6 of its size wide. */
internal class FakeRuler(private val fontScale: Float = 1f) : WidgetRuler {
    override fun width(text: String, size: WidgetTextSize, weight: WidgetWeight): Dp =
        (text.length * 0.6f * size.size * fontScale).dp

    override fun lineHeight(size: WidgetTextSize): Dp = (size.line * fontScale).dp

    override fun at(scale: Float): WidgetRuler = FakeRuler(fontScale * scale)
}
