package com.nivy.wallet

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.io.File

/**
 * The app writes numbers one way, the one chosen in the settings, and reads a typed one back the same
 * way: written by other rules than it's read by, an amount is saved wrong. So the functions that go by
 * the setting (AmountFormatting.kt, and numberFormat for a pattern of its own) are the only ones that
 * format a number. This reads every module's code and texts for whatever else does.
 */
class NumbersWrittenOneWayTest {
    @Test
    fun `no code formats a number on its own`() {
        // when
        val found = formattedOnTheirOwn(mainFiles { it.extension == "kt" }, String::withoutComments)

        // then
        withClue("Write it with AmountFormatting.kt's functions, or with numberFormat:") {
            found.filter { it.path !in Exceptions }.joinToString("\n") shouldBe ""
        }
        // One that no longer formats any would let the next one by.
        withClue("Exceptions still needed:") {
            found.map { it.path }.shouldContainAll(Exceptions.keys)
        }
    }

    @Test
    fun `no text formats a number on its own`() {
        // when
        val texts = mainFiles { it.extension == "xml" && "/res/values" in it.invariantSeparatorsPath }
        val found = formattedOnTheirOwn(texts) { replace(XmlComment, ::blank) }

        // then
        withClue("Take the number as text, %s, already written:") { found.joinToString("\n") shouldBe "" }
    }

    @Test
    fun `a number formatted on its own is found, however that's written`() {
        // given
        val found = listOf(
            """import java.text.NumberFormat""",
            """val runs = NumberFormat.getIntegerInstance().format(all)""",
            """val text = DecimalFormat("#,##0.00").format(rate)""",
            """val separator = DecimalFormatSymbols.getInstance().decimalSeparator""",
            """val short = android.icu.text.CompactDecimalFormat.getInstance(locale, style)""",
            """val whole = "%,.0f".format(amount)""",
            """val months = String.format(Locale.ENGLISH, "%.1f", value)""",
            """val percent = "%+.2f%%".format(rate)""",
            """val escaped = "%%%f".format(rate)""",
            """val count = "%1${'$'}s of %2${'$'},d".format(done, all)""",
            """val tiny = "%e or %g".format(one, other)""",
            """val share = "%.${'$'}{digits}f".format(this)""",
            """val grouped = "%,.${'$'}{decimals}f %s".format(amount, code)""",
            """val quoted = '"' + "%.2f".format(amount) // As it's read""",
            """val link = "https://example.com/?rate=%.4f".format(rate)""",
            """<string name="months">%1${'$'}.1f months</string>""",
        )
        val notFound = listOf(
            """val runs = numberFormat("#,##0").format(all)""",
            """AppNumberFormat.chosen = appPreferences.numberFormat.first()""",
            """val format = prefs[NumberFormat]""",
            """val name = "%s, %d ms, %1${'$'}s%%".format(what, took)""",
            """val part = (phase % 1f) * width""",
            """val share = "Up ${'$'}part%${'$'}{ending}, or ${'$'}rest%.${'$'}found"""",
            """val file = "Nivy%20export"""",
            """// DecimalFormat rounds halves to even, "%.2f" up""",
            """val half = 0.5 // Not "%.1f": it follows the phone's language""",
            """/** What "%,.2f" wrote, a DecimalFormat's pattern now. */""",
        )

        // then
        assertSoftly {
            for (line in found) withClue(line) { line.withoutComments().formatsNumber() shouldBe true }
            for (line in notFound) withClue(line) { line.withoutComments().formatsNumber() shouldBe false }
        }
    }
}

// What formats a number on its own, by its file from the repository's root, and why it's fine there.
private val Exceptions = mapOf(
    "shared/domain/src/main/java/com/nivy/wallet/utils/AppNumberFormat.kt" to
        "Makes the formatter that the functions share, by the setting",
    "shared/domain/src/main/java/com/nivy/domain/usecase/csv/ExportCsvUseCase.kt" to
        "Writes a file for other apps to read: plain numbers, whatever the setting",
    "shared/domain/src/main/java/com/nivy/domain/usecase/insights/InsightsFigures.kt" to
        "Writes the months the money lasts as they're sent to the model, always with a dot",
    "shared/ui/testing/src/main/java/com/nivy/ui/testing/InPlaceFrames.kt" to
        "Says how far an animation is when its test fails: nobody sees it in the app",
)

// Java's and Android's formatters; and, in a format, %f, %e or %g, or a %d with its thousands apart. The
// settings' key NumberFormat is only a name; and %20e is a space in an address, so a width needs decimals,
// which can be a template's. A number put in a text with toString() can't be told from any other value.
private val FormatsNumber = Regex(
    listOf(
        """\b(?:Compact)?DecimalFormat(?:Symbols)?\b""",
        """\bNumberFormat\.""",
        """\b(?:java|android\.icu)\.text\.NumberFormat\b""",
        """\bNumberFormatter\b""",
        """(?<!%)(?:%%)*%(?:\d+\$)?[-+0#,(]*(?:\d*\.(?:\d+|\$\{[^}]*\}))?[eEfgG]""",
        """(?<!%)(?:%%)*%(?:\d+\$)?[-+0#(]*,[-+0#,(]*\d*d""",
    ).joinToString("|")
)

// A text or a character, which can hold what looks like a comment, or a comment.
private val TextOrComment = Regex(
    """"{3}[\s\S]*?"{3}|"[^"\\\n]*+(?:\\.[^"\\\n]*+)*+"|'(?:\\u\w{4}|\\.|[^'\\\n])'|//.*|/\*[\s\S]*?\*/"""
)
private val XmlComment = Regex("""<!--[\s\S]*?-->""")

private data class Found(val path: String, val line: Int, val code: String) {
    override fun toString() = "$path:$line  $code"
}

// The lines of [files] that format a number, outside the comments that [clean] takes out of each.
private fun formattedOnTheirOwn(files: List<File>, clean: String.() -> String): List<Found> = files.flatMap { file ->
    val written = file.readText()
    val lines = written.lines()
    written.clean().lines().mapIndexedNotNull { index, line ->
        if (line.formatsNumber()) {
            Found(file.relativeTo(Repository).invariantSeparatorsPath, index + 1, lines[index].trim())
        } else {
            null
        }
    }
}

private fun String.formatsNumber(): Boolean = FormatsNumber.containsMatchIn(this)

private fun String.withoutComments(): String =
    replace(TextOrComment) { if (it.value.startsWith("/")) blank(it) else it.value }

// The lines a comment is on stay, for what's after it to keep its own.
private fun blank(comment: MatchResult): String = comment.value.filter { it == '\n' }

// The files every module is built from that are [wanted]: not its tests, nor what a build wrote.
private fun mainFiles(wanted: (File) -> Boolean): List<File> = Repository.walkTopDown()
    .onEnter { it.name !in NotModules && !it.name.startsWith(".") }
    .filter { "/src/main/" in it.invariantSeparatorsPath && it.isFile && wanted(it) }
    .toList()

private val NotModules = setOf("build", "buildSrc")

// From the module's folder, where its tests run, up to the one that lists the modules.
private val Repository: File = generateSequence(File("").absoluteFile) { it.parentFile }
    .first { File(it, "settings.gradle.kts").exists() }
