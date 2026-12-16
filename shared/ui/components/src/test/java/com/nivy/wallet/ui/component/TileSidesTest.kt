package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import com.nivy.base.model.Theme
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.TransactionHistoryItem
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale

/**
 * The totals tiles' sides: where the page has Add buttons, both sides have their tile, even with
 * nothing in them; without, as in Search and Reports, a side with no transactions and a total of 0
 * is left out, and with both left out there are no tiles.
 */
class TileSidesTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `with Add buttons, a side with nothing in it keeps its tile`() {
        // given
        val hasAddButtons = true

        // when
        val shown = showsTile(hasAddButtons, count = 0, total = 0.0)

        // then
        shown shouldBe true
    }

    @Test
    fun `without them, a side with no transactions and a total of 0 is left out`() {
        // given
        val hasAddButtons = false

        // when
        val shown = showsTile(hasAddButtons, count = 0, total = 0.0)

        // then
        shown shouldBe false
    }

    @Test
    fun `without them, a side with transactions or a total keeps its tile`() {
        // given: transactions whose total is 0, in a currency without an exchange rate, and a total
        val sides = listOf(2 to 0.0, 0 to 120.0)

        // when
        val shown = sides.map { (count, total) -> showsTile(hasAddButtons = false, count = count, total = total) }

        // then
        shown shouldBe listOf(true, true)
    }

    @Test
    fun `without them, with both sides empty, there are no tiles`() {
        // given
        val nothing = emptyList<TransactionHistoryItem>()

        // when
        draw(nothing, hasAddButtons = false)
        draw(nothing, hasAddButtons = true)

        // then
        val (withoutButtons, withButtons) = frames
        withoutButtons.drawsAnything() shouldBe false
        // With Add buttons, the same empty sides have their tiles.
        withButtons.drawsAnything() shouldBe true
    }

    // The tiles of [history], with totals of 0, on the page.
    private fun draw(history: List<TransactionHistoryItem>, hasAddButtons: Boolean) {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(theme = Theme.LIGHT) {
                    Column {
                        IncomeExpensesCards(
                            history = history,
                            currency = "EUR",
                            income = 0.0,
                            expenses = 0.0,
                            hasAddButtons = hasAddButtons,
                            tileColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
        }
    }

    // Whether anything but the page is drawn.
    private fun BufferedImage.drawsAnything(): Boolean {
        val page = getRGB(0, 0)
        return (0 until height).any { y -> (0 until width).any { x -> getRGB(x, y) != page } }
    }
}
