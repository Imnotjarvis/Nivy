package com.nivy.domain.usecase.csv

import java.io.IOException
import javax.inject.Inject

/**
 * The one CSV reader of the app. Parses per RFC 4180 (quotes are the only escaping, so
 * backslashes in the data survive), accepts every line and row, and undoes the formula guard
 * [ExportCsvUseCase] adds, so an export of the app re-imports unchanged. Values are separated by
 * [separator]: a comma, or a semicolon in spreadsheets that write decimals with a comma.
 */
class ReadCsvUseCase @Inject constructor() {

    /**
     * The rows of [csv] after its first [skipLines] lines, each a list of its values.
     * @throws IOException when a quote opens and never closes: the rest would be one value.
     */
    fun readCsv(csv: String, skipLines: Int = 0, separator: Char = ','): List<List<String>> {
        // A line may end in \n, \r\n or \r. From here on it's \n, inside quotes too.
        val text = csv.lineSequence().drop(skipLines).joinToString("\n")

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val value = StringBuilder()
        var quoted = false

        fun endValue() {
            row += CsvFormulaGuard.unescape(value.toString())
            value.clear()
        }

        fun endRow() {
            endValue()
            rows += row
            row = mutableListOf()
        }

        var i = 0
        while (i < text.length) {
            val char = text[i]
            when {
                char == QUOTE && !quoted && value.isEmpty() -> quoted = true
                // Two quotes are one of the text, also where the quotes around the value are missing.
                char == QUOTE && text.getOrNull(i + 1) == QUOTE -> {
                    value.append(QUOTE)
                    i++
                }
                char == QUOTE && quoted -> quoted = false
                quoted -> value.append(char)
                char == separator -> endValue()
                char == '\n' -> endRow()
                // A quote after the value's start too, like the inches of a 27" screen.
                else -> value.append(char)
            }
            i++
        }
        if (quoted) throw IOException("A quote opens and never closes")
        // The last line may not end in a line break.
        if (value.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}

private const val QUOTE = '"'
