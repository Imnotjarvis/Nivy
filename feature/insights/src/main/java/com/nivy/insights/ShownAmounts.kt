package com.nivy.insights

import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.cents
import com.nivy.insights.answer.savedAmount
import com.nivy.insights.answer.writtenCount
import com.nivy.insights.answer.writtenShare
import com.nivy.insights.answer.writtenTimes
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.keptAmount

// What Insights shows of its amounts. An answer is kept with them written in full, so that one asked
// while the app hides amounts reads right once they show again; they're hidden here, as it's drawn, in
// an answer kept from before as in one still being written. Its panels' values are written again here
// too, each from its number, in the format chosen by then; its words stay as they were written. An answer
// mixes balances, income and spending, and doesn't keep which each amount is of, so all of them are hidden
// once any of the app's are.

/**
 * An amount as Insights only shows it: to the cent, never "-0.00", its [currency]'s code after it, the
 * two kept on one line; hidden while the app hides amounts.
 */
internal fun shownAmount(value: Double, currency: String): String = keptAmount(cents(value) + 0.0, currency)

/**
 * Whether what only hints at an amount is hidden here too, as the shares of them: while the app hides some of
 * its amounts and shows others, which, with a share, would tell a hidden one.
 */
internal val hidesHints: Boolean get() = AmountPrivacy.hidesHint(AmountKind.Mixed)

/** A share as Insights only shows it: as [writtenShare] writes it, or [HiddenAmount] while it [hidesHints]. */
internal fun shownShare(value: Double): String = if (hidesHints) HiddenAmount else writtenShare(value)

/** This panel with its words, its figures' too, each as [written] has it. Its values stay as they are. */
internal fun SavedPanel.reworded(written: (String) -> String): SavedPanel = copy(
    title = written(title),
    finding = written(finding),
    notes = notes.map(written),
    items = items.map { it.copy(label = written(it.label), note = written(it.note)) },
)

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
 * This text without the plus or the minus before each [HiddenAmount] in it, which would tell the larger of what
 * an amount is worked out from.
 */
internal fun String.signsHidden(): String = replace(HiddenSign, "")

/**
 * Whether this value is hidden: an amount, and, while Insights [hidesHints], a share, and a count worked out to
 * its tenth, as how many times one amount goes in another is: how long the balance lasts.
 */
internal val SavedValue.isHidden: Boolean
    get() = when (measure) {
        SavedMeasure.Amount -> AmountPrivacy.hidden
        SavedMeasure.Share -> hidesHints
        SavedMeasure.Count -> hidesHints && written != writtenCount(value)
    }

/** This value as it's drawn: [inFull], or, while it [isHidden], hidden, an amount by its number. */
internal fun SavedValue.asShown(currency: String): SavedValue = when {
    !isHidden -> inFull(currency)
    measure == SavedMeasure.Amount -> copy(written = shownAmount(value, currency))
    else -> copy(written = HiddenAmount)
}

/**
 * This value written again from its number, in the format chosen now, which may not be the one its answer
 * was read in: an amount with [currency]'s code.
 */
internal fun SavedValue.inFull(currency: String): SavedValue = when (measure) {
    SavedMeasure.Amount -> savedAmount(value, currency)
    SavedMeasure.Share -> copy(written = writtenShare(value))
    // Only what was written tells a count kept whole from one worked out to its tenth.
    SavedMeasure.Count -> if (written == writtenCount(value)) this else copy(written = writtenTimes(value))
}

/**
 * This panel as it's drawn: its values [asShown]. Its words come as they're shown already, with those of the
 * scene it's in. Its split stays as it's kept, as its slider works other shares out from it: its parts are
 * written as they're drawn, by [asShown] too.
 */
internal fun SavedPanel.asShown(currency: String): SavedPanel = copy(
    items = items.map { it.copy(value = it.value.asShown(currency)) },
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

private const val WordEnd = """(?![\p{L}\p{Nd}])"""

// A plus or a minus, Swedish's too, before a hidden amount: not the hyphen of a range, as in "10-20%".
private val HiddenSign = Regex("""(?<![\p{L}\p{Nd}*])[-+\u2212](?=\*{4})""")
