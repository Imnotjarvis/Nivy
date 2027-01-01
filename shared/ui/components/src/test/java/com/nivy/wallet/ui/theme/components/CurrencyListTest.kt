package com.nivy.wallet.ui.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.modal.CurrencyModal
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The currencies to pick from, over more than a screen. */
class CurrencyListTest : FingerTest() {
    @Test
    fun `the list stays where it was as a currency down it is picked`() {
        touches({ Currencies() }) {
            // given: the list a good way down
            touch(listOf(Offset(Middle, 1_400f), Offset(Middle, 600f)))
            rest()
            val place = part("ALL")

            // when
            touch(listOf(place.center))
            rest()

            // then
            part("ALL") shouldBe place
        }
    }

    @Composable
    private fun Currencies() = PhoneWindow {
        NivyPreview {
            CurrencyModal(
                title = "Choose currency",
                initialCurrency = NivyCurrency.fromCode("EUR"),
                visible = true,
                dismiss = {},
            ) {}
        }
    }

    private companion object {
        const val Middle = 400f
    }
}
