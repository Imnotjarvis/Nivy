package com.nivy.transaction

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import com.nivy.transaction.EditTransactionViewEvent.OnAmountChanged
import com.nivy.ui.testing.FingerTest
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The editor's number keys under a finger: how they come and go, how the page scrolls under them, and
 * how the amount comes back in sight.
 */
class EditTransactionKeysTouchTest : FingerTest() {
    private val events = mutableListOf<EditTransactionViewEvent>()

    @Test
    fun `with the keys up the page scrolls, its last row clear of them, and typing brings the amount back`() {
        touches({ OnPhone { Editor(HolidayMoney, onEvent = events::add) } }) {
            // when
            touch(listOf(part("100.00 EUR").center))
            rest()
            touch(listOf(part("Category").center, part("Category").center.copy(y = 0f)))

            // then
            part(LastRow).shouldBeInSight()
            part(LastRow).bottom shouldBeLessThan part("7").top

            // when
            val amount = part("100.00 EUR")
            touch(listOf(part("5").center))
            rest()

            // then
            amount.top shouldBeLessThan part("5 EUR").top
            part("5 EUR").shouldBeInSight()
        }
    }

    @Test
    fun `the keys rise as they come up and sink as they go, the page under them staying where it is`() {
        touches({ OnPhone { Editor(SampleExpense) } }) {
            // when
            val description = part("Weekly shop")
            touch(listOf(part("42.50 EUR").center))
            val rising = List(Frames) { nextTop("7") }

            // then
            rest()
            val atRest = part("7").top
            rising.zipWithNext { before, now -> now shouldBeLessThanOrEqual before }
            rising.first() shouldBeGreaterThan atRest
            rising.last() shouldBe atRest
            part("Weekly shop") shouldBe description

            // when
            touch(listOf(part("Enter").center))
            val sinking = List(4) { nextTop("7") }

            // then
            sinking.zipWithNext { before, now -> now shouldBeGreaterThanOrEqual before }
            sinking.last() shouldBeGreaterThan atRest
        }
    }

    @Test
    fun `Enter tapped twice in a row takes the amount once`() {
        touches({ OnPhone { Editor(SampleExpense, onEvent = events::add) } }) {
            // when
            touch(listOf(part("42.50 EUR").center))
            rest()
            touch(listOf(part("7").center))
            val enter = part("Enter").center
            touch(listOf(enter))
            touch(listOf(enter))
            rest()
        }

        // then
        events shouldBe listOf(OnAmountChanged(7.0))
    }

    // Where [name] is on the next frame.
    private suspend fun nextTop(name: String): Float {
        withFrameNanos {}
        return part(name).top
    }

    // A part scrolled out of sight has no height left.
    private fun Rect.shouldBeInSight() {
        height shouldBeGreaterThan 0f
    }

    private companion object {
        const val LastRow = "Leave out of statistics"

        // Enough for the keys to be up: 40 ms each.
        const val Frames = 8
    }
}
