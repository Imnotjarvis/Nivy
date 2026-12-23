package com.nivy.insights.answer

/**
 * What a value in a formula measures, which says what it can be worked out with: an amount, a
 * share, a count, or a plain number, which only scales them, stands for one as the person typed it,
 * or is the whole of a share.
 */
internal enum class Measure {
    /** Money, in the payload's currency. */
    Amount,

    /** A share of a whole: 0.4 for 40%. */
    Share,

    /** How many of something: purchases, days, months. */
    Count,

    /**
     * A number the person typed in the question: it scales a value, or is added to or taken from
     * one as the same kind of value, as 150 more on groceries is an amount.
     */
    Typed,

    /** A fixed factor, as 12 for the months in a year: it scales an amount or a count, nothing else. */
    Factor,

    /** 1, the whole a share is of: a share is added to it, or one is less the other, and nothing else. */
    Whole,
    ;

    /** Whether it's a value of the payload's kind, an amount, a share or a count. */
    val ofPayload: Boolean get() = this == Amount || this == Share || this == Count

    /** Whether it's a plain number, which scales a value. */
    val scales: Boolean get() = this == Typed || this == Factor
}

/**
 * A value in a formula: a number, and what it measures. That can be one of several [measures]: 200 the
 * person typed may be an amount or only scale one, and two amounts divide into a share, or into how
 * many times one goes in the other. A sum knows how many values it adds up, its [terms].
 */
internal data class Quantity(val value: Double, val measures: Set<Measure>, val terms: Int = 1) {
    constructor(value: Double, measure: Measure) : this(value, setOf(measure))
}

/**
 * Works out a placeholder's formula, "spending.avg*12" in {calc:spending.avg*12}: + - * / and
 * brackets over figure ids, whose value [valueOf] knows, and plain numbers, which count only as
 * [measuresOf] says, and may have their thousands' commas, "1,200", as the person may have typed them.
 * Each step checks what its values measure, as [Measure] says they go together: an amount and a count
 * don't add up. A number [measuresOf] has nothing for goes with nothing, but that a sum may be divided
 * by how many values it adds up, for their average. Null when it can't be worked out: an id [valueOf]
 * doesn't know, values that don't go together, a division by zero, or anything else that isn't
 * arithmetic.
 *
 * An id starts with a letter and runs on over letters, digits, dots, dashes and underscores. As a
 * dash is also a minus, a run is read as the longest id it starts with that's followed by a dash or
 * nothing: "spending.2026-11-spending.2026-10" is one point less another.
 */
internal fun calc(
    expression: String,
    valueOf: (String) -> Quantity?,
    measuresOf: (Double) -> Set<Measure>,
): Quantity? = try {
    Calc(expression.replace(ThousandsComma, ""), valueOf, measuresOf).value()
        .takeIf { it.value.isFinite() && it.measures.isNotEmpty() }
} catch (_: Unworkable) {
    null
}

// What [a] and [b] add up to, or one less the other: two of a kind, a value and a number the person typed,
// which counts as its kind, or a share and its whole; nothing when they don't go together.
private fun sumOf(a: Measure, b: Measure): Set<Measure> = when {
    a == b && (a.ofPayload || a == Measure.Typed) -> setOf(a)
    a == Measure.Typed && b.ofPayload -> setOf(b)
    b == Measure.Typed && a.ofPayload -> setOf(a)
    setOf(a, b) == setOf(Measure.Share, Measure.Whole) -> setOf(Measure.Share)
    else -> emptySet()
}

// What [a] times [b] measures: a value scaled by a plain number, an amount by a share, or a share by a
// share; nothing when they don't go together, as an amount times an amount.
private fun productOf(a: Measure, b: Measure): Set<Measure> = when {
    a.scales || b.scales -> setOfNotNull(scaled(a, b) ?: scaled(b, a))
    a == Measure.Share && b == Measure.Share -> setOf(Measure.Share)
    setOf(a, b) == setOf(Measure.Amount, Measure.Share) -> setOf(Measure.Amount)
    else -> emptySet()
}

// What [a] over [b] measures: a value scaled down by a plain number, two of a kind compared, as a share or
// how many times one goes in the other, or an amount over a count, an amount each; nothing when they don't
// go together.
private fun quotientOf(a: Measure, b: Measure): Set<Measure> = when {
    b.scales -> setOfNotNull(scaled(a, b))
    a == b && a.ofPayload -> setOf(Measure.Share, Measure.Count)
    a == Measure.Amount && b == Measure.Count -> setOf(Measure.Amount)
    else -> emptySet()
}

// [value] scaled by [by], when it's a plain number that scales: anything by a number the person typed,
// an amount or a count by a factor. Two numbers are typed only when both are.
private fun scaled(value: Measure, by: Measure): Measure? = when {
    !by.scales || value == Measure.Whole -> null
    value.scales -> if (value == Measure.Typed && by == Measure.Typed) Measure.Typed else Measure.Factor
    by == Measure.Typed -> value
    value == Measure.Amount || value == Measure.Count -> value
    else -> null
}

// What can't be worked out, as the reading stops at it.
private class Unworkable : Exception("Not a formula the phone works out")

// A recursive descent over the formula: sums of products of signed operands.
private class Calc(
    private val text: String,
    private val valueOf: (String) -> Quantity?,
    private val measuresOf: (Double) -> Set<Measure>,
) {
    private var at = 0

    fun value(): Quantity {
        val value = sum()
        if (next() != null) fail()
        return value
    }

    private fun sum(): Quantity {
        var value = product()
        while (true) {
            value = when (next()) {
                '+' -> after { product() }.let { added(value, it, terms = value.terms + it.terms) }
                '-' -> added(value, negative(after { product() }), terms = value.terms)
                else -> return value
            }
        }
    }

    private fun product(): Quantity {
        var value = signed()
        while (true) {
            value = when (next()) {
                '*' -> multiplied(value, after { signed() })
                '/' -> divided(value, after { signed() })
                else -> return value
            }
        }
    }

    private fun signed(): Quantity = when (next()) {
        '-' -> negative(after { signed() })
        '+' -> after { signed() }
        else -> operand()
    }

    private fun operand(): Quantity {
        val char = next() ?: fail()
        return when {
            char == '(' -> after { sum() }.also { if (next() == ')') at++ else fail() }
            char.isAsciiDigit() || char == '.' -> number()
            char.isAsciiLetter() -> id()
            else -> fail()
        }
    }

    private fun number(): Quantity {
        val start = at
        while (at < text.length && (text[at].isAsciiDigit() || text[at] == '.')) at++
        val number = text.substring(start, at).toDoubleOrNull() ?: fail()
        return Quantity(number, measuresOf(number))
    }

    private fun id(): Quantity {
        val start = at
        while (at < text.length && text[at].isIdChar()) at++
        val run = text.substring(start, at)
        // The longest id the run starts with, followed by a dash, a minus, or by nothing.
        val ends = listOf(run.length) + run.indices.filter { run[it] == '-' }.reversed()
        val (end, value) = ends.firstNotNullOfOrNull { end -> valueOf(run.take(end))?.let { end to it } } ?: fail()
        at = start + end
        return value
    }

    private fun added(a: Quantity, b: Quantity, terms: Int) =
        Quantity(a.value + b.value, together(a, b, ::sumOf), terms)

    private fun multiplied(a: Quantity, b: Quantity) = Quantity(a.value * b.value, together(a, b, ::productOf))

    private fun divided(a: Quantity, b: Quantity): Quantity {
        if (b.value == 0.0) fail()
        val average = b.measures.isEmpty() && b.value == a.terms.toDouble()
        return Quantity(a.value / b.value, if (average) a.measures else together(a, b, ::quotientOf))
    }

    // What [a] and [b] come to, for each thing one may measure with each the other may.
    private fun together(a: Quantity, b: Quantity, of: (Measure, Measure) -> Set<Measure>): Set<Measure> =
        a.measures.flatMap { one -> b.measures.flatMap { other -> of(one, other) } }.toSet().ifEmpty { fail() }

    private fun negative(a: Quantity) = a.copy(value = -a.value)

    // Steps over the operator under the cursor, then reads what follows it.
    private inline fun after(read: () -> Quantity): Quantity {
        at++
        return read()
    }

    // The next character that isn't a space, left where it is; null at the end.
    private fun next(): Char? {
        while (at < text.length && text[at].isWhitespace()) at++
        return text.getOrNull(at)
    }

    private fun fail(): Nothing = throw Unworkable()
}

// A comma before a number's last three digits, or before three and another comma.
private val ThousandsComma = Regex("""(?<=\d),(?=\d{3}(?!\d))""")

private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private fun Char.isIdChar(): Boolean = isAsciiLetter() || isAsciiDigit() || this == '.' || this == '-' || this == '_'
