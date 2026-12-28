package com.nivy.widget.balance

import android.content.res.Resources
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.masked
import com.nivy.wallet.utils.shortenAlways
import com.nivy.wallet.utils.shouldShortAmount
import com.nivy.wallet.utils.unbroken
import com.nivy.widget.look.WidgetWeight

/** All the balance widget can say, written as the settings have it, before it's known how much of it fits. */
internal sealed interface WidgetWords {
    /** While the app is locked: that it is, and nothing else. */
    data class Locked(val text: String) : WidgetWords

    data class Open(
        val balanceLabel: String,
        val balance: WidgetMoney,
        /** The month the figures are of, by its name or its days; empty until the worker has read it. */
        val month: String,
        val incomeLabel: String,
        val income: WidgetMoney,
        val expensesLabel: String,
        val expenses: WidgetMoney,
        /** Null until the worker has read which month it is. */
        val spent: SpentWords?,
        /** What the month comes to, as under Home's tiles: its cash flow, and what's left a day. */
        val monthLines: List<MonthLine>,
        val addExpense: String,
        val expense: String,
        val incomeButton: String,
    ) : WidgetWords
}

/** What was spent this month, in a sentence. */
internal data class SpentWords(
    /** "Spent in December", over the amount. */
    val label: String,
    /** "Spent in Dec". */
    val shortLabel: String,
    /** "Spent 1,187.65 EUR in Dec". */
    val onOneLine: List<Piece>,
    /** "Spent 1,187.65 EUR" and "in December". */
    val onTwoLines: List<List<Piece>>,
)

/** One of [WidgetWords.Open.monthLines], in the color it has on Home. */
internal data class MonthLine(val text: String, val tone: Tone)

/** What the widget says of what the worker kept for it. */
internal fun WalletBalanceWidgetNumbers.Shown.words(resources: Resources): WidgetWords {
    if (appLocked) return WidgetWords.Locked(resources.getString(R.string.app_locked))
    fun money(amount: Double, group: AmountGroup) =
        WidgetMoney(widgetAmount(amount, currency, hidden = group in hidden, numberFormat), currency)

    val expenses = money(expense, AmountGroup.SPENDING)
    return WidgetWords.Open(
        balanceLabel = resources.getString(R.string.active_balance),
        balance = money(balance, AmountGroup.BALANCES),
        // On two lines, days are broken between the two, after the dash.
        month = period.split(Dash).joinToString("$NoBreakSpace- ") { it.unbroken() },
        incomeLabel = resources.getString(R.string.income),
        income = money(income, AmountGroup.INCOME),
        expensesLabel = resources.getString(R.string.expenses),
        expenses = expenses,
        spent = spentWords(expenses.whole, resources),
        monthLines = listOfNotNull(cashflowLine(resources), leftADay?.let { leftADayLine(it, resources) }),
        addExpense = resources.getString(R.string.add_expense),
        expense = resources.getString(R.string.expense),
        incomeButton = resources.getString(R.string.income),
    )
}

/**
 * How the widget writes the balance, the income and the expenses: in [currency]'s format, shortened from
 * 100k on (123.46k), or masked while the settings hide its group of amounts. Home's tiles write the income
 * and the expenses the same way, but Home has the balance in full. It goes by [hidden] and [format], which
 * the worker read from the settings, not by what the app's screens go by (AmountPrivacy,
 * AppNumberFormat.chosen): those aren't set in a process started for the widget alone. Without its code,
 * which stays, hidden or not.
 */
internal fun widgetAmount(
    amount: Double,
    currency: String,
    hidden: Boolean,
    format: NumberDisplayFormat,
): String = when {
    hidden -> amount.masked(NivyCurrency.fromCode(currency))
    shouldShortAmount(amount) -> shortenAlways(amount, format)
    else -> amount.formatAlways(currency, format)
}

private fun WalletBalanceWidgetNumbers.Shown.spentWords(amount: String, resources: Resources): SpentWords? {
    if (inMonth.isEmpty() || inMonthShort.isEmpty()) return null
    val month = inMonth.whole()
    fun spent(what: String) = resources.getString(R.string.widget_spent, what)

    // The amount stands out of its sentence: the rest is context.
    fun pieces(sentence: String): List<Piece> = listOf(
        Piece(sentence.substringBefore(amount), Tone.Gray),
        Piece(amount, weight = WidgetWeight.Medium),
        Piece(sentence.substringAfter(amount), Tone.Gray),
    ).filter { it.text.isNotEmpty() }

    return SpentWords(
        label = spent(month),
        shortLabel = spent(inMonthShort.whole()),
        onOneLine = pieces(spent("$amount $inMonthShort")),
        onTwoLines = listOf(pieces(spent(amount)), listOf(Piece(inMonth, Tone.Gray))),
    )
}

// "since Nov 25", its date never broken: only the space after its first word breaks.
private fun String.whole(): String = substringBefore(' ') + " " + substringAfter(' ').unbroken()

// As Home has it: not at 0, green for a gain and red for a loss, or in the text's color and without its sign
// where some amounts hide and some show, as the two would tell which of the income and the expenses is larger.
private fun WalletBalanceWidgetNumbers.Shown.cashflowLine(resources: Resources): MonthLine? {
    val cashflow = income - expense
    if (cashflow == 0.0 && !hidesFlowSign) return null
    val text = resources.getString(
        R.string.cashflow,
        if (cashflow > 0 && !hidesFlowSign) "+" else "",
        flowAmount(cashflow),
        currency,
    )
    val tone = when {
        hidesFlowSign -> Tone.Text
        cashflow < 0 -> Tone.Loss
        else -> Tone.Income
    }
    return MonthLine(text.amountsUnbroken(currency), tone)
}

// As Home has it too: below zero it's nothing, in red, unless that would tell a hidden amount.
private fun WalletBalanceWidgetNumbers.Shown.leftADayLine(left: LeftADay, resources: Resources): MonthLine =
    if (left.amount < 0 && !hidesFlowSign) {
        val nothing = if (left.lastDay) R.string.home_left_today_nothing else R.string.home_left_a_day_nothing
        MonthLine(resources.getString(nothing), Tone.Loss)
    } else {
        val amount = "${flowAmount(left.amount)} $currency".unbroken()
        val line = if (left.lastDay) R.string.home_left_today else R.string.home_left_a_day
        MonthLine(resources.getString(line, amount), Tone.Text)
    }

// What the income and the expenses come to hides with either, and is in full, as in Home's lines.
private fun WalletBalanceWidgetNumbers.Shown.flowAmount(amount: Double): String = when {
    hidesFlowSign -> HiddenAmount
    AmountGroup.INCOME in hidden || AmountGroup.SPENDING in hidden -> amount.masked(NivyCurrency.fromCode(currency))
    else -> amount.formatAlways(currency, numberFormat)
}

/** Between the two days that name a month from another day than the 1st. */
internal const val Dash = " - "
