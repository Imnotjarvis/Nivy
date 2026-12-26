package com.nivy.search

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test

/** Where the results are scrolled to as what the page shows changes. */
class SearchScrollTest {
    private lateinit var root: RootForTest
    private var state by mutableStateOf(SearchSample.Salary)

    // How far down the results are, on each frame.
    private val scrolled = mutableListOf<Float>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        scrolled += results().config[SemanticsProperties.VerticalScrollAxisRange].value()
    }

    @Test
    fun `the same search read again leaves the results where they are`() {
        // when: exchange rates came, and the days come to more
        val left = scrollThen {
            state = state.copy(
                transactions = state.transactions
                    .map { if (it is TransactionHistoryDateDivider) it.copy(income = it.income + 1) else it }
                    .toImmutableList()
            )
        }

        // then
        left shouldBeGreaterThan 0f
        scrolled.last() shouldBe left
    }

    @Test
    fun `another search shows its results from their top`() {
        // when
        val left = scrollThen { state = SearchSample.Restaurant }

        // then
        left shouldBeGreaterThan 0f
        scrolled.last() shouldBe 0f
    }

    // Scrolls the results down, then does [change]; how far down they were at it.
    private fun scrollThen(change: () -> Unit): Float {
        var left = 0f
        paparazzi.gif(start = 0, end = 2_000, fps = Fps) {
            NivyPreview(timeProvider = SearchSample.November18) {
                root = LocalView.current as RootForTest
                LaunchedEffect(Unit) {
                    repeat(Fps / 2) { withFrameNanos {} }
                    checkNotNull(results().config[SemanticsActions.ScrollBy].action)(0f, (400 * PxPerDp).toFloat())
                    repeat(Fps / 2) { withFrameNanos {} }
                    left = scrolled.last()
                    change()
                }
                SearchUi(uiState = state, focusSearch = false, onEvent = {})
            }
        }
        return left
    }

    private fun results() = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        .single { SemanticsActions.ScrollBy in it.config && SemanticsProperties.VerticalScrollAxisRange in it.config }

    private companion object {
        const val Fps = 20
    }
}
