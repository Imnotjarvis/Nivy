package com.nivy.insights

import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.cents
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.keptAmount

// What Insights shows of its amounts. An answer is kept with them written in full, so that one asked
// while the app hides amounts reads right once they show again; they're hidden here, as it's drawn, in
// an answer kept from before as in one still being written.

/**
 * An amount as Insights only shows it: to the cent, never "-0.00", its [currency]'s code after it, the
 * two kept on one line; hidden while the app hides amounts.
 */
internal fun shownAmount(value: Double, currency: String): String = keptAmount(cents(value) + 0.0, currency)

/** This panel with its words, its figures' too, each as [written] has it. Its values stay as they are. */
internal fun SavedPanel.reworded(written: (String) -> String): SavedPanel = copy(
    title = written(title),
    finding = written(finding),
    notes = notes.map(written),
    items = items.map { it.copy(label = written(it.label), note = written(it.note)) },
)

/**
 * This text of an answer, a sentence or a panel's words, as it's drawn: as it's kept, or, while the app
 * hides amounts, with its [amountsHidden].
 */
internal fun String.asShown(currency: String): String = if (AmountPrivacy.hidden) amountsHidden(currency) else this

/**
 * This text with [HiddenAmount] in the place of each amount of [currency] in it, a number with the
 * currency's code after it: in any phone's digits and separators, as it's kept as it was written then.
 * The sign before it and the code stay, and so does every other number: a share, a count, a date. With no
 * currency known yet, "", as while the first question's totals are on their way, the phone has written none.
 */
internal fun String.amountsHidden(currency: String): String {
    if (currency.isEmpty()) return this
    // One the model wrote itself, as "3,000 EUR" or "5k EUR", has a plain space before its code.
    return replace(Regex("$Number[kK]?(?=[\u00A0 ]${Regex.escape(currency)}$WordEnd)"), HiddenAmount)
}

/**
 * This value as it's drawn: an amount hidden while the app hides them, going by its number, with the
 * code it was written with, or [currency]'s; a share or a count as it is.
 */
internal fun SavedValue.asShown(currency: String): SavedValue =
    if (AmountPrivacy.hidden && measure == SavedMeasure.Amount) {
        copy(written = shownAmount(value, written.substringAfterLast('\u00A0', missingDelimiterValue = currency)))
    } else {
        this
    }

/**
 * This panel as it's drawn, the amounts in its words and its figures hidden while the app hides them.
 * Its split stays as it's kept, as its slider works other shares out from it: its parts are hidden as
 * they're drawn, by [asShown] too.
 */
internal fun SavedPanel.asShown(currency: String): SavedPanel = if (AmountPrivacy.hidden) {
    reworded { it.asShown(currency) }.let { panel ->
        panel.copy(
            items = panel.items.map { it.copy(value = it.value.asShown(currency)) },
            against = against?.asShown(currency),
        )
    }
} else {
    this
}

/** These parts of a salary split as they're drawn, hidden while the app hides amounts. */
internal fun SavedSplitParts.asShown(currency: String): SavedSplitParts = copy(
    salary = salary.asShown(currency),
    bills = bills.asShown(currency),
    investments = investments.asShown(currency),
    setAside = setAside.asShown(currency),
    spendingMoney = spendingMoney.asShown(currency),
    left = left.asShown(currency),
    over = over?.let { it.copy(amount = it.amount.asShown(currency)) },
)

// Digits, a phone's own too, with one separator at most between any two: a point, a comma, an apostrophe,
// a no-break space, narrow or not, or Arabic's or Fula's own marks.
private const val Number = """\p{Nd}+(?:[.,'\u2019\u00A0\u202F\u066B\u066C\u2E41]\p{Nd}+)*"""

private const val WordEnd = """(?![\p{L}\p{Nd}])"""
