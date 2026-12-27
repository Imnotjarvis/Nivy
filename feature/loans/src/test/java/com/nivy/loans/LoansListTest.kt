package com.nivy.loans

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.Theme
import com.nivy.loans.loan.LoanScreenState
import com.nivy.loans.loan.LoansOneList
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * What the loans list offers for the loans it has: the reorder button only with two open loans or
 * more, as only the open loans are put in order, however many are paid back; and a tile for each
 * side with a loan open, none for a side with none. And its bar, but while only some amounts are
 * hidden. Read from the nodes laid out, by the button's tag, the tiles' labels and a row's height.
 */
class LoansListTest {
    private var root: RootForTest? = null
    private var nodes: List<SemanticsNode> = emptyList()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        nodes = root?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = false).orEmpty()
    }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `two open loans can be put in order`() {
        // when
        list(LoanSamples.listState(open = listOf(LoanSamples.CarShown, LoanSamples.MumShown), paidBack = emptyList()))

        // then
        tags() shouldContain ReorderButton
    }

    @Test
    fun `one open loan has no reorder button, however many are paid back`() {
        // when
        list(LoanSamples.listState(open = listOf(LoanSamples.CarShown)))

        // then
        tags() shouldNotContain ReorderButton
    }

    @Test
    fun `with every loan paid back there's no reorder button`() {
        // when
        list(LoanSamples.listState(open = emptyList()))

        // then
        tags() shouldNotContain ReorderButton
    }

    @Test
    fun `a side with a loan open has its tile, one with none has none`() {
        // when: the car and Mum's money borrowed, nothing lent still open
        list(LoanSamples.listState(open = listOf(LoanSamples.CarShown, LoanSamples.MumShown)))

        // then
        texts() shouldContain "You owe"
        texts() shouldNotContain "You're owed"
    }

    @Test
    fun `with loans open on both sides there are both tiles`() {
        // when
        list(LoanSamples.listState())

        // then
        texts() shouldContain "You owe"
        texts() shouldContain "You're owed"
    }

    @Test
    fun `a loan read as open and as paid back is a row in each`() {
        // when: its last record deleted, the list reloads
        list(
            LoanSamples.listState(open = listOf(LoanSamples.CarShown), paidBack = listOf(LoanSamples.CarShown)),
            paidBackUnfolded = true,
        )

        // then: with the same key twice, the list would have thrown
        texts().count { it == LoanSamples.CarShown.loan.name.value } shouldBe 2
    }

    @Test
    fun `an open loan's bar goes, with the space over it, while only some amounts are hidden`() {
        // given
        val shown = rowHeight()

        // when
        AmountPrivacy.hidden = true
        val allHidden = rowHeight()
        AmountPrivacy.groups = setOf(AmountGroup.BALANCES)
        val balancesHidden = rowHeight()

        // then: a bar of 12 dp, 12 dp under the name
        allHidden shouldBe shown
        shown - balancesHidden shouldBe (24 * PxPerDp).toInt()
    }

    // The car's row, the only open loan's, in px.
    private fun rowHeight(): Int {
        list(LoanSamples.listState(open = listOf(LoanSamples.CarShown), paidBack = emptyList()))
        return nodes.single { it.config.getOrNull(SemanticsProperties.TestTag) == "loan_item" }.size.height
    }

    // The list with [state], its loans paid back folded unless said, on the samples' stopped clock.
    private fun list(state: LoanScreenState, paidBackUnfolded: Boolean = false) {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
                root = LocalView.current as RootForTest
                LoansOneList(
                    state = state,
                    paidBackUnfolded = paidBackUnfolded,
                    setPaidBackUnfolded = {},
                    onBack = {},
                    onOpen = {},
                    onReorder = {},
                )
            }
        }
    }

    private fun tags(): List<String> = nodes.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }

    private fun texts(): List<String> =
        nodes.flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
}

// The reorder button's tag.
private const val ReorderButton = "reorder_button"
