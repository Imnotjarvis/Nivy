package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A page's big figure, as it shows and hidden: what it writes, and what TalkBack reads. */
class BalanceRowTest : HiddenAmountsTest() {
    @Test
    fun `hidden, the figure keeps its sign, its own or the page's`() {
        balanceText(-1_234.5, "EUR", prefix = null, hidden = false) shouldBe "-1,234.50"
        balanceText(-1_234.5, "EUR", prefix = null, hidden = true) shouldBe "-****"
        balanceText(1_234.5, "EUR", prefix = "+", hidden = false) shouldBe "+1,234.50"
        balanceText(1_234.5, "EUR", prefix = "+", hidden = true) shouldBe "+****"
        balanceText(0.0, "EUR", prefix = null, hidden = true) shouldBe "****"
    }

    @Test
    fun `the figure is hidden with the app's amounts, and TalkBack then reads that rather than asterisks`() {
        // when
        amountsLeftOn { NivyPreview { BalanceRow(currency = "EUR", balance = 1_234.5) } } shouldBe emptySet()

        // then
        read.first() shouldBe listOf("1,234.50 EUR")
        said shouldBe listOf("Hidden")
    }

    @Test
    fun `the figure hides by its kind, without its sign where that would tell another amount`() {
        // given
        val figure = @Composable {
            NivyPreview {
                Column {
                    BalanceRow(currency = "EUR", balance = -1_234.5, kind = AmountKind.Balance)
                    BalanceRow(currency = "EUR", balance = -200.0, kind = AmountKind.Flow)
                }
            }
        }

        // then
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES), page = figure) shouldBe setOf("-200.00 EUR")
        amountsLeftOn(hiding = setOf(AmountGroup.INCOME), page = figure) shouldBe setOf("-1,234.50 EUR")
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES, AmountGroup.INCOME), page = figure) shouldBe emptySet()
        amountsLeftOn(page = figure) shouldBe emptySet()

        // when
        AmountPrivacy.groups = setOf(AmountGroup.INCOME)
        AmountPrivacy.hidden = true

        // then
        balanceText(-200.0, "EUR", prefix = null, hidden = true, AmountKind.Flow) shouldBe "****"
        balanceText(-200.0, "EUR", prefix = null, hidden = true, AmountKind.Spending) shouldBe "-****"
    }

    @Test
    fun `a figure the page says isn't hidden shows also while the others are`() {
        AmountPrivacy.hidden = true

        tapThrough { NivyPreview { BalanceRow(currency = "EUR", balance = 1_234.5, hiddenMode = false) } }

        said shouldBe listOf("1,234.50 EUR")
    }
}
