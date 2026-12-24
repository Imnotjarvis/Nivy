package com.nivy.reports.trends

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/**
 * A month ahead tapped on Trends stays face on over another range and once it's scrolled away and back; as
 * there's nothing ahead to show anymore, it's let go.
 */
class TrendsAheadKeptTest : FingerTest() {
    private var state by mutableStateOf(TrendsSample.State)

    // Scrolled to the months ahead.
    private val list = LazyListState(0, px(MonthsAhead))

    @Test
    fun `a month ahead stays picked over another range`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(MonthPicked)

        // when
        state = state.over(TrendsRange.SixMonths)
        rest()

        // then
        part(MonthPicked)
    }

    @Test
    fun `it stays picked once it's scrolled away and back`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(MonthPicked)

        // when
        list.requestScrollToItem(list.layoutInfo.totalItemsCount - 1)
        rest()
        check(list.layoutInfo.visibleItemsInfo.none { it.key == "ahead" }) { "The months ahead are still on screen" }
        list.requestScrollToItem(0, px(MonthsAhead))
        rest()

        // then
        part(MonthPicked)
    }

    @Test
    fun `it's let go as there's nothing ahead to show`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(MonthPicked)

        // when
        state = TrendsSample.State.copy(detail = TrendsSample.Detail.copy(outlook = null))
        rest()
        state = TrendsSample.State
        rest()

        // then
        part(NonePicked)
    }

    // Trends in [state], with a [finger] on it.
    private fun trends(finger: suspend Finger.() -> Unit) = touches(
        { NivyPreview(timeProvider = TrendsSample.November9) { TrendsUi(state, onEvent = {}, listState = list) } },
        finger,
    )

    // On the nearest month's ridge, over the notes.
    private fun aMonth(): Offset = part(NonePicked).let { Offset(it.center.x, it.top - px(OverNotes)) }

    private companion object {
        const val MonthPicked = "Drag to move the target, tap to go back"
        const val NonePicked = "Tap a month to see it whole"

        // In dp: how far down the page the panel's title is, and the front ridge over what's to tap.
        const val MonthsAhead = 756
        const val OverNotes = 80

        // The phone's 2 pixels a dp.
        fun px(dp: Int) = dp * 2
    }
}
