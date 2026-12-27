package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import com.nivy.wallet.ui.component.amount.AmountKey
import com.nivy.wallet.ui.component.amount.AmountRules
import com.nivy.wallet.ui.component.amount.TypedAmount
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.formatGrouped

/**
 * An editor's amount, typed right in its page ([EditorPage]): whether the number keys are up, and what
 * they made of the amount since.
 *
 * It's given once, as the keys close, and only if it's an amount. Enter keeps them up until it is one.
 * Anything else on the page that's tapped closes them all the same, with [close] or [closing]: what isn't
 * an amount, as a sum divided by zero, is dropped, and the amount there was stays.
 */
@Stable
class AmountTyping internal constructor(
    private val edited: State<EditedAmount>,
    private val onAmountChange: State<(Double) -> Unit>,
    private val keys: EditorKeys,
    typed: MutableState<TypedAmount?> = nothingTyped(),
) {
    /** Whether the keys are up. */
    val isOpen: Boolean get() = keys.isUp

    // Null until a key changes the amount: opening the keys alone gives nothing.
    private var typed by typed

    private val rules: AmountRules get() = AmountRules(currency)

    internal val currency: String get() = edited.value.currency

    internal val emptyAmount: String? get() = edited.value.emptyAmount

    /** The amount as the page shows it: what's typed or, until a key changes it, the one there is. */
    internal val shown: TypedAmount
        get() = typed?.withRules(rules) ?: TypedAmount.of(edited.value.amount, rules)

    /**
     * Whether the amount doesn't show, as the app hides amounts of its kind: one the keys gave does, as it was
     * typed here, and any does while they're up. Any other was saved before, or filled in from what was.
     */
    val isHidden: Boolean
        get() {
            val (amount, currency) = edited.value
            val saved = amount.takeUnless { it == keys.given }
            return !isOpen && hiddenInForm(amount, saved, currency, edited.value.kind)
        }

    /** What's typed so far, 0 while that's nothing; null until a key changes the amount there is. */
    val typedAmount: Double? get() = typed?.let { entered ?: 0.0 }

    // An amount that can be left empty is 0 then.
    private val entered: Double? get() = shown.entered ?: 0.0.takeIf { emptyAmount != null && shown.isEmpty }

    /** Brings the keys up. */
    fun open() {
        keys.isUp = true
    }

    internal fun press(key: AmountKey) {
        val before = shown
        val after = before.press(key)
        if (after !== before) typed = after
    }

    /** Enter: gives the amount and closes the keys. False when it isn't one: they stay up. */
    internal fun enter(): Boolean {
        if (entered == null) return false
        close()
        return true
    }

    /** Closes the keys, keeping what's typed if it's an amount. */
    fun close() {
        if (!isOpen) return
        val amount = typed?.let { entered }
        keys.isUp = false
        typed = null
        if (amount != null) {
            keys.given = amount
            onAmountChange.value(amount)
        }
    }

    /** [step], for something else on the page to do when it's tapped: the keys close first. */
    fun closing(step: () -> Unit): () -> Unit = {
        close()
        step()
    }
}

/** An editor's number keys: whether they're up, from the first frame when they [startsUp], and what they gave. */
@Stable
internal class EditorKeys(startsUp: Boolean) {
    var isUp by mutableStateOf(startsUp)

    /** The last amount they gave: null until they do. */
    var given by mutableStateOf<Double?>(null)
}

private fun nothingTyped(): MutableState<TypedAmount?> = mutableStateOf(null)

/** The amount a page edits, in [currency] and of this [kind]; [emptyAmount] stands for none, where it can be empty. */
@Immutable
internal data class EditedAmount(
    val amount: Double,
    val currency: String,
    val emptyAmount: String?,
    val kind: AmountKind = AmountKind.Mixed,
)

/**
 * The typing of an editor's [amount]; the keys are up from the first frame when it [startsOpen], as for
 * a new transaction. What's typed goes to [onAmountChange]; the amount it starts from hides by its [kind].
 * [emptyAmount] is for an amount that can be left empty, as a quick add's: shown in its place, and given
 * as 0. The keys and what's typed on them stay as they are while the page is drawn anew, as once the app is
 * unlocked, and so does that an amount was typed here ([AmountTyping.isHidden]).
 */
@Composable
fun rememberAmountTyping(
    amount: Double,
    currency: String,
    startsOpen: Boolean = false,
    emptyAmount: String? = null,
    kind: AmountKind = AmountKind.Mixed,
    onAmountChange: (Double) -> Unit,
): AmountTyping {
    val edited = rememberUpdatedState(EditedAmount(amount, currency, emptyAmount, kind))
    val changed = rememberUpdatedState(onAmountChange)
    val keys = retain { EditorKeys(startsUp = startsOpen) }
    // What's typed is text, and goes once numbers are written otherwise, as another language of the phone's
    // can write them: 1234.5 read with a decimal comma would be given as 1.2345.
    val written = remember(AppNumberFormat.chosen) { (-1234.5).formatGrouped(decimals = 1) }
    val typed = retain(written) { nothingTyped() }
    return remember(keys, typed) { AmountTyping(edited, changed, keys, typed) }
}
