package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.AmountGroup
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After

/**
 * A test that no amount can be read on a page, nor on the sheets it opens, once the app hides its
 * amounts: [amountsLeftOn] gives back those that still can, and there should be none; or, once it hides
 * only some of them, that just the others can.
 *
 * It goes by what the page and its sheets say to TalkBack, which every text is part of. What a chart
 * writes on its canvas isn't: a picture shows that.
 */
abstract class HiddenAmountsTest : PageTapTest() {
    /** What the page and the sheet over it said on the last frame, each text and description apart. */
    protected var said: List<String> = emptyList()
        private set

    // What they said on the frames since the amounts were hidden; null until then.
    private var saidHidden: MutableSet<List<String>>? = null

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    /**
     * Draws [page] with its amounts shown, hides them, does [steps] in turn as [tapThrough] does, and
     * gives back each text that still has an amount in it, from the moment they were hidden to the
     * last frame: a text written before then and kept is found too. The [phone] is as tall as a long
     * page, so that all of it is there without scrolling.
     *
     * An amount is a number beside a currency's code, one with two decimals that isn't a percentage,
     * or a shortened one (123.46k), in a text, or in what an icon or a control says for itself. What's
     * typed in a field isn't looked at, as it shows on purpose. [mayStay] names the few that stay, as
     * they're written: "under 15 EUR".
     *
     * Only the amounts of the groups [hiding] are hidden, all of them unless it says so. With [shares],
     * the texts with a percentage in them are given back too, as one can tell a hidden amount from one
     * that shows.
     */
    protected fun amountsLeftOn(
        vararg steps: () -> Unit,
        mayStay: Set<String> = emptySet(),
        phone: DeviceConfig = phoneAt2x(height = WholePage),
        hiding: Set<AmountGroup> = AmountGroup.All,
        shares: Boolean = false,
        page: @Composable () -> Unit,
    ): Set<String> {
        saidHidden = null
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = hiding
        try {
            tapThrough(
                { AmountPrivacy.hidden = true },
                // Once the page has been drawn again without them.
                { saidHidden = mutableSetOf() },
                *steps,
                phone = phone,
                page = page,
            )
        } finally {
            showAmounts()
        }
        val frames = saidHidden.orEmpty()
        check(frames.any { it.isNotEmpty() }) { "The page says nothing at all: is it drawn?" }
        return frames.flatMapTo(mutableSetOf()) { amountsIn(it, mayStay, shares) }
    }

    override fun onFrame(root: RootForTest) {
        said = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).flatMap { node ->
            val config = node.config
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(config.getOrNull(SemanticsProperties.StateDescription))
        }
        saidHidden?.add(said)
    }

    private companion object {
        // 4,000 dp, at 2 pixels a dp: longer than any page with a sample's data.
        const val WholePage = 8_000
    }
}

/**
 * Those of the texts [said], in the order they're read, that have an amount in them besides what
 * [mayStay], their no-break spaces written as spaces. A number with its code in the text after it, as
 * a figure has them, counts as one text. With [shares], those with a percentage in them too.
 */
internal fun amountsIn(
    said: List<String>,
    mayStay: Set<String> = emptySet(),
    shares: Boolean = false,
): List<String> {
    val texts = said.map(::plainSpaces)
    val figures = texts.zipWithNext().filter { (number, code) -> NumberAlone.matches(number) && code in Codes }
        .map { (number, code) -> "$number $code" }
    // Not part of a longer number: "15 EUR" may stay, and 1,215 EUR may not.
    val staying = mayStay.map { Regex("(?<![\\d.,])${Regex.escape(plainSpaces(it))}(?!\\d)") }
    return (texts + figures).filter { text ->
        val rest = staying.fold(text) { left, stays -> stays.replace(left, "…") }
        Money.any { it.containsMatchIn(rest) } || shares && Share.containsMatchIn(rest)
    }
}

private fun plainSpaces(text: String): String = text.replace('\u00A0', ' ').replace('\u202F', ' ')

private val Codes: Set<String> by lazy { NivyCurrency.getAvailable().map { it.code }.toSet() }

// With its thousands apart and any decimals: 8,450.00.
private const val Number = """\d[\d,]*(?:\.\d+)?"""

private val NumberAlone = Regex("""[-+\u2212]?$Number""")

private val Share = Regex("""\d ?%""")

private val Money: List<Regex> by lazy {
    val code = Codes.joinToString("|", prefix = "(?:", postfix = ")")
    listOf(
        // Beside a currency's code, on either side of it: 8,450 EUR.
        Regex("""$Number[km]? ?$code\b"""),
        Regex("""\b$code ?[-+\u2212]?\d"""),
        // With two decimals, not a percentage's, nor a date's as 30.11.2027 is written: 12.50.
        Regex("""(?<![\d.,])\d[\d,]*\.\d{2}(?!\d| ?%|\.\d)"""),
        // Shortened: 123.46k, 1m.
        Regex("""(?<![\w.,])$Number[km]\b"""),
    )
}
