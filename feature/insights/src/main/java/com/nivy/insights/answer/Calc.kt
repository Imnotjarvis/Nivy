package com.nivy.insights.answer

/**
 * Works out a placeholder's expression, "spending.avg*12" in {calc:spending.avg*12}: + - * / and
 * brackets over plain numbers and figure ids, which [valueOf] knows the value of. Null when it can't
 * be: an id [valueOf] doesn't know, a division by zero, or anything else that isn't arithmetic.
 *
 * An id starts with a letter and runs on over letters, digits, dots, dashes and underscores. As a
 * dash is also a minus, a run is read as the longest id it starts with that's followed by a dash or
 * nothing: "spending.2026-11-spending.2026-10" is one point less another.
 */
internal fun calc(expression: String, valueOf: (String) -> Double?): Double? = try {
    Calc(expression, valueOf).value().takeIf { it.isFinite() }
} catch (_: Unworkable) {
    null
}

// What can't be worked out, as the reading stops at it.
private class Unworkable : Exception("Not an expression the phone works out")

// A recursive descent over the expression: sums of products of signed operands.
private class Calc(private val text: String, private val valueOf: (String) -> Double?) {
    private var at = 0

    fun value(): Double {
        val value = sum()
        if (next() != null) fail()
        return value
    }

    private fun sum(): Double {
        var value = product()
        while (true) {
            when (next()) {
                '+' -> value += after { product() }
                '-' -> value -= after { product() }
                else -> return value
            }
        }
    }

    private fun product(): Double {
        var value = signed()
        while (true) {
            when (next()) {
                '*' -> value *= after { signed() }
                '/' -> value /= after { signed() }.takeIf { it != 0.0 } ?: fail()
                else -> return value
            }
        }
    }

    private fun signed(): Double = when (next()) {
        '-' -> -after { signed() }
        '+' -> after { signed() }
        else -> operand()
    }

    private fun operand(): Double {
        val char = next() ?: fail()
        return when {
            char == '(' -> after { sum() }.also { if (next() == ')') at++ else fail() }
            char.isAsciiDigit() || char == '.' -> number()
            char.isAsciiLetter() -> id()
            else -> fail()
        }
    }

    private fun number(): Double {
        val start = at
        while (at < text.length && (text[at].isAsciiDigit() || text[at] == '.')) at++
        return text.substring(start, at).toDoubleOrNull() ?: fail()
    }

    private fun id(): Double {
        val start = at
        while (at < text.length && text[at].isIdChar()) at++
        val run = text.substring(start, at)
        // The longest id the run starts with, followed by a dash, a minus, or by nothing.
        val ends = listOf(run.length) + run.indices.filter { run[it] == '-' }.reversed()
        val (end, value) = ends.firstNotNullOfOrNull { end -> valueOf(run.take(end))?.let { end to it } } ?: fail()
        at = start + end
        return value
    }

    // Steps over the operator under the cursor, then reads what follows it.
    private inline fun after(read: () -> Double): Double {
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

private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

private fun Char.isIdChar(): Boolean = isAsciiLetter() || isAsciiDigit() || this == '.' || this == '-' || this == '_'
