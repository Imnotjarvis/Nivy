package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.util.UUID

/** Where the account sheet opens on a list longer than the screen: at what's chosen. */
class AccountSheetScrollTest : FingerTest() {
    private val accounts = List(30) { previewAccount("Account $it", Color.Blue) }
    private val card = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = accounts[20].id,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = 5,
        statementClosingDay = null,
        creditLimit = null,
    )

    private var visible by mutableStateOf(true)
    private var account by mutableStateOf(accounts.first())
    private var creditCard by mutableStateOf<CreditCard?>(null)

    @Test
    fun `an account far down the list is in sight as the sheet opens, in the middle of it`() {
        // given
        account = accounts[15]

        // when
        touches({ Sheet() }) {
            // then
            val chosen = part("Account 15")
            chosen.shouldBeInSight()
            // As much of the list shows over it as under it, but for the foot's own room.
            (chosen.center.y - Top) / (part(Foot).top - Top) shouldBeGreaterThan 0.4f
            (chosen.center.y - Top) / (part(Foot).top - Top) shouldBeLessThan 0.6f
        }
    }

    @Test
    fun `a card chosen, or the last account, is in sight too`() {
        // given
        account = accounts[20]
        creditCard = card

        // when
        touches({ Sheet() }) {
            // then
            part("Visa").shouldBeInSight()

            // when: opened again on another
            visible = false
            rest()
            account = accounts.last()
            creditCard = null
            visible = true
            rest()

            // then
            part("Account 29").shouldBeInSight()
        }
    }

    @Test
    fun `with what's chosen in sight already, the sheet opens at its top`() {
        // given
        account = accounts[3]

        // when
        touches({ Sheet() }) {
            // then
            part("Pay with").shouldBeInSight()
            part("Account 3").shouldBeInSight()
            // Clipped away, the ones past the screen have no room at all.
            part("Account 29").height shouldBe 0f
        }
    }

    // Whole, over the sheet's foot.
    private fun Rect.shouldBeInSight() {
        height shouldBeGreaterThan 0f
        top shouldBeGreaterThan Top
        bottom shouldBeLessThan part(Foot).top
    }

    @Composable
    private fun Sheet() = NivyPreview {
        AccountSheet(
            visible = visible,
            title = "Pay with",
            accounts = accounts.map(::choice).toImmutableList(),
            account = account,
            creditCard = creditCard,
            onChoose = { _, _ -> },
            onAddAccount = {},
            dismiss = {},
        )
    }

    private fun choice(account: Account) = AccountChoice(
        account = account,
        cards = if (account.id == card.account) persistentListOf(card) else persistentListOf(),
    )

    private companion object {
        const val Foot = "modal_close_button"

        // The sheet's top: 24 dp under the screen's, at 2 pixels a dp.
        const val Top = 48f
    }
}
