package com.nivy.balance.detail

import androidx.compose.runtime.Composable
import com.nivy.balance.BalanceSample
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate

/** The day a finger on Spent each day's chart picks, on the sample: November 2026 seen on the 9th. */
class SpentEachDayTouchTest : FingerTest() {
    private val november = checkNotNull(BalanceSample.State.detail)
    private val picked = mutableListOf<LocalDate>()

    @Test
    fun `a tap picks the day under it, and none ahead of today`() {
        // when: on the 5th, then on the 20th
        touches({ Panel(november) }) {
            touch(listOf(bar(day = 5)))
            rest()
            touch(listOf(bar(day = 20)))
        }

        // then
        picked shouldBe listOf(5, 9).map { LocalDate.of(2026, 11, it) }
    }

    @Test
    fun `in a month still ahead there's no day to pick`() {
        // given
        val ahead = november.copy(
            today = null,
            actualPoints = 0,
            spentByPoint = november.points.map { 0.0 }.toImmutableList(),
        )

        // when
        touch({ Panel(ahead) }) { listOf(bar(day = 5)) }

        // then
        picked shouldBe emptyList()
    }

    // The middle of a [day]'s slot, one of November's 30.
    private fun bar(day: Int) = part("month_daily_bars").at(across = (day - 0.5f) / 30)

    @Composable
    private fun Panel(detail: MonthDetail) {
        NivyPreview(timeProvider = BalanceSample.November9) {
            SpentEachDayPanel(
                detail = detail,
                currency = "EUR",
                links = detail.links("November 2026"),
                picked = null,
                onPick = picked::add,
            )
        }
    }
}
