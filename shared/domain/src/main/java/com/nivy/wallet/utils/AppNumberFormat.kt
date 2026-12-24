package com.nivy.wallet.utils

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.NumberDisplayFormat
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * How the app writes a number to show, and reads back one that's typed. The number keys write an
 * amount as text, then read that text to save it: read with other separators than it was written
 * with, 1,234.56 would be saved as 1.23456. So both take their symbols from here, as does every
 * formatter (AmountFormatting.kt, and [numberFormat] for a pattern of one's own). Amounts stored,
 * backed up, exported or sent to a model never go by this: those are plain numbers.
 */
object AppNumberFormat {
    /**
     * The format chosen in the settings. The app's root view model sets it from them: before the
     * first screen, and as it changes. Every formatter reads it, so choosing another redraws what's on
     * screen. The balance widget reads the setting itself: it's drawn without the app open too, and
     * nothing sets this then.
     */
    var chosen: NumberDisplayFormat by mutableStateOf(NumberDisplayFormat.Default)

    /**
     * The phone's own language, the first of its list, which [NumberDisplayFormat.PHONE] goes by. The
     * app sets it as its process starts. It isn't [Locale.getDefault]: the app has only English texts,
     * so Android makes English its default on any phone that lists English, whatever comes first. Unit
     * tests leave it at that default, which stands for the phone's language there.
     */
    @Volatile
    var phoneLanguage: () -> Locale = Locale::getDefault
}

/** The separators, the digits and the minus of a number written in this format. */
fun NumberDisplayFormat.symbols(): DecimalFormatSymbols = when (this) {
    NumberDisplayFormat.PHONE -> phoneSymbols(AppNumberFormat.phoneLanguage())
    NumberDisplayFormat.COMMA -> plainSymbols(decimal = ',', grouping = '.')
    NumberDisplayFormat.POINT -> plainSymbols(decimal = '.', grouping = ',')
}

/** A formatter that writes [pattern] in [format]: the only place that makes one for the screen. */
fun numberFormat(pattern: String, format: NumberDisplayFormat = AppNumberFormat.chosen): DecimalFormat =
    DecimalFormat(pattern, format.symbols())

// English's, for its digits 0-9 and its plain minus, whatever the phone's language has.
private fun plainSymbols(decimal: Char, grouping: Char) = DecimalFormatSymbols.getInstance(Locale.ENGLISH).apply {
    decimalSeparator = decimal
    groupingSeparator = grouping
}

/**
 * [language]'s own symbols. Where the app is worded in a language that writes 0-9 and the phone's
 * writes other digits, as on an Egyptian phone that lists English too, they have 0-9: the dates and
 * the counts in the app's words do, and a page has one kind of digits.
 */
private fun phoneSymbols(language: Locale): DecimalFormatSymbols {
    val symbols = DecimalFormatSymbols.getInstance(language)
    val otherDigits = symbols.zeroDigit != '0' &&
        DecimalFormatSymbols.getInstance(Locale.getDefault()).zeroDigit == '0'
    return if (otherDigits) DecimalFormatSymbols.getInstance(language.withLatinDigits()) else symbols
}

// The Unicode extension for 0-9, which a language with digits of its own has separators for too.
private fun Locale.withLatinDigits(): Locale =
    Locale.Builder().setLocale(this).setUnicodeLocaleKeyword("nu", "latn").build()
