package com.nivy.reports.trends

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.period
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.YearMonth

/**
 * A month ahead tapped on Trends stays face on over another range and once it's scrolled away and back; as
 * it begins, or there's nothing ahead to show anymore, it's let go.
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
        part(December)

        // when
        state = state.over(TrendsRange.SixMonths)
        rest()

        // then
        part(December)
    }

    @Test
    fun `it stays picked once it's scrolled away and back`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(December)

        // when
        list.requestScrollToItem(list.layoutInfo.totalItemsCount - 1)
        rest()
        check(list.layoutInfo.visibleItemsInfo.none { it.key == "ahead" }) { "The months ahead are still on screen" }
        list.requestScrollToItem(0, px(MonthsAhead))
        rest()

        // then
        part(December)
    }

    @Test
    fun `it's let go as there's nothing ahead to show`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(December)

        // when
        state = TrendsSample.State.copy(detail = TrendsSample.Detail.copy(outlook = null))
        rest()
        state = TrendsSample.State
        rest()

        // then
        part(Title)
        isNotPicked(December)
    }

    @Test
    fun `it's let go as it begins, and the month after it isn't picked in its place`() = trends {
        // given
        touch(listOf(aMonth()))
        rest()
        part(December)

        // when
        state = decemberBegun()
        rest()

        // then
        part(Title)
        isNotPicked(January)
    }

    @Test
    fun `the month after stays picked as the nearest one begins`() = trends {
        // given
        touch(listOf(theMonthAfter()))
        rest()
        part(January)

        // when
        state = decemberBegun()
        rest()

        // then
        part(January)
    }

    // Trends in [state], with a [finger] on it.
    private fun trends(finger: suspend Finger.() -> Unit) = touches(
        { NivyPreview(timeProvider = TrendsSample.November9) { TrendsUi(state, onEvent = {}, listState = list) } },
        finger,
    )

    // On the nearest month's ridge, December's, over the notes.
    private fun aMonth(): Offset = part(TapAMonth).let { Offset(it.center.x, it.top - px(OverNotes)) }

    // Left of the ridges, where January's name is.
    private fun theMonthAfter(): Offset = part(TapAMonth).let { Offset(it.left, it.top - px(OverNotes + NextRidge)) }

    // The sample's trends once December is the current month.
    private fun decemberBegun(): TrendsState {
        val months = TrendsSample.Detail.months
        val december = months.last().copy(period = YearMonth.of(2026, 12).period())
        return TrendsSample.State.copy(
            detail = TrendsSample.Detail.copy(months = (months.drop(1) + december).toImmutableList()),
        )
    }

    // The panel names a month beside its title only while it's picked.
    private fun isNotPicked(month: String) {
        shouldThrow<NoSuchElementException> { part(month) }
    }

    private companion object {
        const val Title = "Three months ahead"
        const val TapAMonth = "Tap a month to see it whole"
        const val December = "Dec 2026"
        const val January = "Jan 2027"

        // In dp: how far down the page the panel's title is, the front ridge over what's to tap, and
        // the next ridge's floor over the front one's.
        const val MonthsAhead = 756
        const val OverNotes = 80
        const val NextRidge = 28

        // The phone's 2 pixels a dp.
        fun px(dp: Int) = dp * 2
    }
}
