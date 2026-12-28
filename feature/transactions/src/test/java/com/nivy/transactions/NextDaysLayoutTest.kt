package com.nivy.transactions

import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.Scheduled
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveSize
import org.junit.Test

/** An account's next 30 days, on a narrow phone and in larger text. */
class NextDaysLayoutTest : LaidOutTest() {
    @Test
    fun `a day held moves nothing under it, whatever the balance`() {
        listOf(411 to 1f, 360 to 1f, 360 to 1.3f).forEach { (width, textSize) ->
            listOf(50.0, 2_500.0, 12_345.0, 1_234_567.0).forEach { balance ->
                // when
                val places = listOf(null, 0, 1, 29).map { held ->
                    panel(width, textSize, ahead(balance, Scheduled), held)
                    level("See what's scheduled")
                }

                // then
                withClue("$width dp wide, text $textSize times as large, $balance: $places") {
                    places.distinct() shouldHaveSize 1
                }
            }
        }
    }

    private fun panel(width: Int, textSize: Float, nextDays: NextDays, held: Int? = null) =
        draw(width, textSize) {
            NivyPreview(timeProvider = Asked) {
                NextDaysPanel(nextDays = nextDays, held = held, onHold = {}, open = false, onOpenChange = {})
            }
        }
}
