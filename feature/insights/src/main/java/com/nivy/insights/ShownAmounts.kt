package com.nivy.insights

import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.cents
import com.nivy.insights.answer.TypedAmounts
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.answer.writtenCount
import com.nivy.insights.answer.writtenShare
import com.nivy.insights.answer.writtenTimes
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.keptAmount

// What Insights shows of its amounts. An answer is kept with them written in full, so that one asked
// while the app hides amounts reads right once they show again; they're hidden here, as it's drawn, in
// an answer kept from before as in one still being written. Its panels' values are written again here
// too, each from its number, in the format chosen by then; its words stay as they were written.

/**
 * An amount as Insights only shows it: to the cent, never "-0.00", its [currency]'s code after it, the
 * two kept on one line; hidden while the app hides amounts.
 */
internal fun shownAmount(value: Double, currency: String): String = keptAmount(cents(value) + 0.0, currency)

/**
 * This answer as it's drawn with its question: as it's kept, or, while the app hides amounts, without the
 * ones the person typed ([TypedAmounts]), in the question, and in the words the model repeats them in,
 * with or without a currency. The rest of its amounts are hidden by [asShown].
 */
internal fun SavedAnswer.typedAmountsHidden(): SavedAnswer {
    val typed = question?.takeIf { AmountPrivacy.hidden }?.let { TypedAmounts(it, currency) } ?: return this
    return copy(
        question = question?.let(typed::hiddenIn),
        lines = lines.map(typed::hiddenIn),
        panels = panels.map { panel ->
            panel.copy(
                title = typed.hiddenIn(panel.title),
                finding = typed.hiddenIn(panel.finding),
                notes = panel.notes.map(typed::hiddenIn),
                items = panel.items.map { it.copy(label = typed.hiddenIn(it.label), note = typed.hiddenIn(it.note)) },
            )
        },
    )
}

/**
 * This text of an answer, a sentence or a panel's words, as it's drawn: as it's kept, or, while the app
 * hides amounts, with its [amountsHidden].
 */
internal fun String.asShown(currency: String): String = if (AmountPrivacy.hidden) amountsHidden(currency) else this

/**
 * This text with [HiddenAmount] in the place of each amount of [currency] in it, a number with the
 * currency's code after it: in any phone's digits and separators, as it's kept as it was written then.
 * The sign before it and the code stay, and so does every other number: a share, a count, a date. An
 * answer kept before its currency was has none, "": then any code in capitals counts, after the
 * no-break space the phone writes before one.
 */
internal fun String.amountsHidden(currency: String): String {
    // One the model wrote itself, as "3,000 EUR" or "5k EUR", has a plain space before its code.
    val code = if (currency.isEmpty()) AnyCode else "[\u00A0 ]${Regex.escape(currency)}"
    return replace(Regex("$Number[kK]?(?=$code$WordEnd)"), HiddenAmount)
}

/** This value as it's drawn: [inFull], but for an amount while the app hides them, hidden by its number. */
internal fun SavedValue.asShown(currency: String): SavedValue =
    if (AmountPrivacy.hidden && measure == SavedMeasure.Amount) {
        copy(written = shownAmount(value, codeOr(currency)))
    } else {
        inFull(currency)
    }

/**
 * This value written again from its number, in the format chosen now, which may not be the one its answer
 * was read in: an amount with [currency]'s code, or, without one, the code it was written with.
 */
internal fun SavedValue.inFull(currency: String): SavedValue = when (measure) {
    SavedMeasure.Amount -> savedAmount(value, codeOr(currency))
    SavedMeasure.Share -> copy(written = writtenShare(value))
    // Only what was written tells a count kept whole from one worked out to its tenth.
    SavedMeasure.Count -> if (written == writtenCount(value)) this else copy(written = writtenTimes(value))
}

private fun SavedValue.codeOr(currency: String): String =
    currency.ifEmpty { written.substringAfterLast('\u00A0', missingDelimiterValue = "") }

/**
 * This panel as it's drawn: its values [asShown], and the amounts in its words hidden while the app hides
 * them. Its split stays as it's kept, as its slider works other shares out from it: its parts are written
 * as they're drawn, by [asShown] too.
 */
internal fun SavedPanel.asShown(currency: String): SavedPanel = copy(
    title = title.asShown(currency),
    finding = finding.asShown(currency),
    notes = notes.map { it.asShown(currency) },
    items = items.map { item ->
        item.copy(
            label = item.label.asShown(currency),
            value = item.value.asShown(currency),
            note = item.note.asShown(currency),
        )
    },
    against = against?.asShown(currency),
)

/** These parts of a salary split as they're drawn, each [asShown]. */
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
// a no-break space, narrow or not, or Arabic's own marks, its comma too, or Fula's.
private const val Number = """\p{Nd}+(?:[.,'\u2019\u00A0\u202F\u066B\u066C\u060C\u2E41]\p{Nd}+)*"""

// A code of capitals, digits among them or none, after a no-break space.
private const val AnyCode = """\u00A0(?=[0-9]*[A-Z])[A-Z0-9]+"""

private const val WordEnd = """(?![\p{L}\p{Nd}])"""
