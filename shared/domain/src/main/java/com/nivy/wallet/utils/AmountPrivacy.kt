package com.nivy.wallet.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType

/**
 * Whether the app hides its amounts, writing [HiddenAmount] in their place, and which of them. The app's
 * root view model sets both from the settings: before the first screen, and as they change. Every
 * formatter that writes an amount to show reads it ([format], [formatAmount], [amountAndCode],
 * [keptAmount], [shortenAmount], and the stats screens' own), so switching it redraws what's on screen.
 * What's typed, saved or compared goes by [formatAlways] instead. The balance widget reads the settings
 * itself: it's drawn without the app open too, and nothing sets this then.
 */
object AmountPrivacy {
    /** Whether anything is hidden at all: the switch, and Home's eye. */
    var hidden: Boolean by mutableStateOf(false)

    /** The groups hidden while [hidden] is on: never none. */
    var groups: Set<AmountGroup> by mutableStateOf(AmountGroup.All)

    /** Whether an amount of this [kind] is hidden: any of the groups it's worked out from is. */
    fun hides(kind: AmountKind): Boolean = hidden && kind.groups.any { it in groups }

    /**
     * Whether to hide what isn't an amount but would tell one of this [kind]: a percentage, a number of
     * months, a sign, a color, a line or a bar beside another. Only while some amounts are hidden and some
     * show, as it's one that shows that it could be worked out from. With all of them hidden it stays.
     */
    fun hidesHint(kind: AmountKind): Boolean = hides(kind) && groups != AmountGroup.All

    /**
     * Whether an amount of this [kind] hides its sign too, and the color that goes by it: one worked out from
     * several groups, as cash flow, whose sign tells which of them is larger. An income's plus and an
     * expense's minus only say what they are, and stay.
     */
    fun hidesSign(kind: AmountKind): Boolean = kind.groups.size > 1 && hidesHint(kind)

    /**
     * Whether a chart leaves out its line or its bars of this [kind], beside those of the [others]: hidden
     * where one of them shows, it could be measured against it. Hidden all together they stay, as shapes.
     */
    fun hidesBeside(kind: AmountKind, vararg others: AmountKind): Boolean = hides(kind) && others.any { !hides(it) }
}

/**
 * What an amount is or is worked out from, by its [groups]: it's hidden while any of them is. An amount
 * nobody says the kind of is [Mixed], so it hides rather than shows.
 */
enum class AmountKind(vararg groups: AmountGroup) {
    /** What's held or owed now: an account's balance, the net worth, an investment's value, what's left of a loan. */
    Balance(AmountGroup.BALANCES),

    /** What came in or will, a loan's payments that come in too. */
    Income(AmountGroup.INCOME),

    /** What went out or will: expenses, transfers, budgets, what a card used, a loan's payments that go out. */
    Spending(AmountGroup.SPENDING),

    /** Income less spending, or a part of it: cash flow, what's saved, what's set aside, what's left a day. */
    Flow(AmountGroup.INCOME, AmountGroup.SPENDING),

    /** What was put in an investment, and its gain: its value less what was moved there. */
    Invested(AmountGroup.BALANCES, AmountGroup.SPENDING),

    /**
     * All of them: a balance at another time than now, a change between two, a total since the first
     * transaction, a loan's size. Two balances and what went out between them tell what came in.
     */
    Mixed(AmountGroup.BALANCES, AmountGroup.INCOME, AmountGroup.SPENDING),
    ;

    internal val groups: Set<AmountGroup> = groups.toSet()
}

/** The kind of a transaction's amount, by its type: a transfer is money moved, as an expense is. */
val TransactionType.amountKind: AmountKind
    get() = when (this) {
        TransactionType.INCOME -> AmountKind.Income
        TransactionType.EXPENSE, TransactionType.TRANSFER -> AmountKind.Spending
    }

/** The kind of what [income] less [expenses] comes to: with nothing on one side, it's the other alone. */
fun flowKind(income: Double, expenses: Double): AmountKind = when {
    expenses == 0.0 -> AmountKind.Income
    income == 0.0 -> AmountKind.Spending
    else -> AmountKind.Flow
}

/** The kind of what a total of the kind [income] less one of the kind [expenses] comes to. */
fun flowKind(income: AmountKind, expenses: AmountKind): AmountKind =
    if (AmountKind.Mixed in listOf(income, expenses)) AmountKind.Mixed else AmountKind.Flow
