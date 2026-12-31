package com.nivy.wallet.ui.component.amount

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.amountToDoubleOrNull
import com.nivy.wallet.utils.formatGrouped
import com.nivy.wallet.utils.formatInputAmount
import com.nivy.wallet.utils.formatInt
import com.nivy.wallet.utils.localDecimalSeparator
import java.math.BigDecimal
import java.math.MathContext

/**
 * An amount as it's typed: a number, or a sum typed straight in ("12.50+30"), which it works out. Each
 * key gives another one ([press]); this one stays as it is.
 *
 * Its numbers are written as the app writes them (`AppNumberFormat`), with the format's digits, separators
 * and minus, and a sum's signs are kept apart from them, so a number below zero is never taken for a sign
 * and a number.
 */
class TypedAmount private constructor(
    private val rules: AmountRules,
    /** The numbers of a sum with a sign after them. */
    internal val parts: List<Part> = emptyList(),
    /** The number being typed: empty after a sign, or with nothing typed. */
    internal val number: String = "",
    // While it's the amount it opened on, the first digit replaces it.
    private val asOpened: Boolean = false,
) {
    internal class Part(val number: String, val sign: AmountKey.Sign)

    val isEmpty: Boolean get() = parts.isEmpty() && number.isEmpty()

    val isSum: Boolean get() = parts.isNotEmpty()

    val takesDecimals: Boolean get() = rules.takesDecimals

    /** All that's typed: "12.50+30". */
    val text: String get() = parts.joinToString("") { it.number + it.sign.symbol } + number

    /** What a sum comes to, as it's written; null for a number alone, and for a sum divided by zero. */
    val comesTo: String? get() = if (isSum) workedOut()?.let(rules.asText) else null

    /** Whether it's a sum that comes to less than zero, where the amount can't: it isn't entered. */
    val isRefused: Boolean get() = !rules.canBeBelowZero && (sum ?: 0.0) < 0

    /**
     * What Enter takes: a number alone as it's typed, a sum as what it comes to is written, so what's
     * saved is what was read. Null when there's nothing to take.
     */
    val entered: Double? get() = if (isSum) sum.takeUnless { isRefused } else number.amountToDoubleOrNull()

    private val sum: Double? get() = comesTo?.amountToDoubleOrNull()

    /** This amount after [key]: the same one when the key changes nothing. */
    fun press(key: AmountKey): TypedAmount = when (key) {
        is AmountKey.Digit -> withDigit(key.value)
        is AmountKey.Sign -> withSign(key)
        AmountKey.Separator -> withSeparator()
        AmountKey.Backspace -> withoutLast()
        AmountKey.Clear -> TypedAmount(rules)
        AmountKey.PlusMinus -> turned()
    }

    /** What's typed, by other [rules]: its currency can change meanwhile, as the account it's for does. */
    fun withRules(rules: AmountRules): TypedAmount = TypedAmount(rules, parts, number, asOpened)

    private fun withDigit(digit: Int): TypedAmount =
        formatInputAmount(rules.currency, numberToAddTo(), newSymbol = formatInt(digit.toLong()), rules.decimals)
            ?.let { TypedAmount(rules, parts, it) }
            ?: this

    private fun withSeparator(): TypedAmount {
        val whole = numberToAddTo().ifEmpty { formatInt(0) }
        val separator = localDecimalSeparator()
        return if (takesDecimals && separator !in whole) TypedAmount(rules, parts, whole + separator) else this
    }

    private fun numberToAddTo(): String = if (asOpened) "" else number

    private fun withSign(sign: AmountKey.Sign): TypedAmount {
        // Right after another sign it takes its place; with nothing typed it goes on from the 0 shown.
        val before = if (number.isEmpty()) parts.dropLast(1) else parts
        val last = number.ifEmpty { parts.lastOrNull()?.number ?: formatInt(0) }
        return TypedAmount(rules, before + Part(last.removeSuffix(localDecimalSeparator()), sign))
    }

    private fun withoutLast(): TypedAmount = when {
        asOpened -> TypedAmount(rules)

        number.isEmpty() -> TypedAmount(rules, parts.dropLast(1), parts.lastOrNull()?.number.orEmpty())

        // A digit less moves the grouping, and never adds decimals, so any count of them is fine.
        else -> TypedAmount(
            rules = rules,
            parts = parts,
            number = formatInputAmount(rules.currency, number.dropLast(1), newSymbol = "", Int.MAX_VALUE).orEmpty(),
        )
    }

    private fun turned(): TypedAmount = when {
        // What a sum comes to takes its place, as an amount it opens on would.
        isSum -> sum?.let { of(-it, rules) } ?: this

        number.isEmpty() -> this

        // Turned as it's written, not as a number: "-0." is still on its way to -0.50. Its minus is the
        // format's own, all that comes before the digits of a number below zero.
        else -> TypedAmount(
            rules = rules,
            number = if (number.first().isDigit()) {
                formatInt(-1).takeWhile { !it.isDigit() } + number
            } else {
                number.dropWhile { !it.isDigit() }
            },
            asOpened = asOpened,
        )
    }

    // × and ÷ go before + and −: each product is worked out whole, then added. A sign with nothing after
    // it is left out. In decimals, as on paper: as Doubles, 0.30−0.10−0.20 comes to just under zero.
    private fun workedOut(): Double? {
        val numbers = (parts.map { it.number } + number).filter { it.isNotEmpty() }
            .map { it.amountToDoubleOrNull()?.takeIf(Double::isFinite)?.toBigDecimal() ?: return null }
        var total = BigDecimal.ZERO
        var product = numbers.first()
        parts.zip(numbers.drop(1)).forEach { (part, next) ->
            when (part.sign) {
                AmountKey.Sign.Times -> product *= next

                AmountKey.Sign.DividedBy -> {
                    if (next.signum() == 0) return null
                    product = product.divide(next, MathContext.DECIMAL128)
                }

                AmountKey.Sign.Plus, AmountKey.Sign.Minus -> {
                    total += product
                    product = if (part.sign == AmountKey.Sign.Minus) -next else next
                }
            }
        }
        return (total + product).toDouble().takeIf(Double::isFinite)
    }

    companion object {
        /** The amount a pad opens on: [amount] as it's written, or nothing typed for none, and for 0. */
        fun of(amount: Double?, rules: AmountRules): TypedAmount {
            val number = amount?.takeIf { it != 0.0 }?.let(rules.asText).orEmpty()
            return TypedAmount(rules, number = number, asOpened = number.isNotEmpty())
        }
    }
}

/**
 * How numbers are written now, to retain a [TypedAmount] by. It's text, and goes once they're written otherwise, as
 * another language of the phone's can write them: 1234.5 read with a decimal comma would be entered as 1.2345.
 */
@Composable
internal fun numbersWritten(): String = remember(AppNumberFormat.chosen) { (-1234.5).formatGrouped(decimals = 1) }
