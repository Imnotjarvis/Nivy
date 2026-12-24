package com.nivy.accounts

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What's under Accounts' header keeps its room, whichever of its parts are there: the totals, which
 * Settings can take away, the chips that filter by type, and the month over full cards. Measured on
 * the nodes as laid out, from the header's buttons down to the first card.
 */
@RunWith(TestParameterInjector::class)
class AccountsSpacingTest {
    private lateinit var root: RootForTest
    private var parts = emptyMap<Part, ClosedFloatingPointRange<Double>>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        val nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
        parts = Part.entries.mapNotNull { part ->
            nodes.firstOrNull { it.reads(part.words) || it.tag() == part.words }?.let { part to it.rows() }
        }.toMap()
    }

    @Test
    fun `without the totals, what comes next is 16 dp under the header`(
        @TestParameter typeChips: Boolean,
        @TestParameter compact: Boolean,
    ) {
        // when
        draw(totalShown = false, typeChips = typeChips, compact = compact)

        // then
        val expected = listOfNotNull(
            Part.Header to 0.0,
            (Part.Chips to 16.0).takeIf { typeChips },
            (Part.Month to 16.0).takeUnless { compact },
            Part.Card to if (compact) 16.0 else 8.0,
        )
        assertRooms(expected)
    }

    @Test
    fun `under the totals, the chips, the month and the cards keep the same room`(@TestParameter compact: Boolean) {
        // when
        draw(totalShown = true, typeChips = true, compact = compact)

        // then
        val expected = listOfNotNull(
            Part.Header to 0.0,
            Part.Totals to 16.0,
            Part.Chips to null,
            (Part.Month to 16.0).takeUnless { compact },
            Part.Card to if (compact) 16.0 else 8.0,
        )
        assertRooms(expected)
    }

    private fun draw(totalShown: Boolean, typeChips: Boolean, compact: Boolean) = paparazzi.snapshot {
        root = LocalView.current as RootForTest
        AccountsTabSample(Theme.LIGHT, compact = compact, totalShown = totalShown, typeChips = typeChips)
    }

    // The parts there, top to bottom, each with its room under the one before it, or null for the chips
    // under the totals: only the totals' first line is found, not where they end.
    private fun assertRooms(expected: List<Pair<Part, Double?>>) {
        val there = parts.entries.sortedBy { it.value.start }.map { it.key }
        assertEquals("the parts, top to bottom", expected.map { it.first }, there)
        expected.zipWithNext { (above, _), (part, room) ->
            if (room != null) {
                val actual = parts.getValue(part).start - parts.getValue(above).endInclusive
                assertEquals("${part.name}'s room under ${above.name} (dp)", room, actual, Tolerance)
            }
        }
    }

    private fun SemanticsNode.reads(words: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words }

    private fun SemanticsNode.tag() = config.getOrNull(SemanticsProperties.TestTag)

    private fun SemanticsNode.rows() =
        (positionInRoot.y / PxPerDp).let { top -> top..top + size.height / PxPerDp }

    // Each with what it reads or, with no words of its own, its tag.
    private enum class Part(val words: String) {
        Header("add_account"),
        Totals("Active balance"),
        Chips("accounts_type_filter"),
        Month("Income and expenses this month"),
        Card("Phyre"),
    }

    private companion object {
        const val Tolerance = 0.5
    }
}
