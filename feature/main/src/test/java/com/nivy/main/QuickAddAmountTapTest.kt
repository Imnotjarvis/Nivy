package com.nivy.main

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.TransactionType
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** The amount pad of Lunch, a quick add without an amount of its own. */
class QuickAddAmountTapTest : PageTapTest() {
    private var asking by mutableStateOf<QuickAdd?>(Lunch)
    private val entered = mutableListOf<Double>()

    @Test
    fun `the pad keeps the amount entered until it's gone, and opens empty the next time`() {
        // when
        tapThrough(tap("1"), tap("2"), tap("Enter"), { asking = Lunch }) {
            NivyPreview {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    QuickAddAmount(
                        quickAdd = asking,
                        baseData = AppBaseData("EUR", persistentListOf(Cash), persistentListOf()),
                        onAmount = { entered += it },
                        dismiss = { asking = null },
                    )
                }
            }
        }

        // then
        entered shouldBe listOf(12.0)
        lastOf("Lunch") shouldContain "12 EUR"
        words shouldContainAll listOf("Lunch", "0 EUR")
        words shouldNotContain "12 EUR"
    }

    private companion object {
        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR")
        val Lunch = previewQuickAdd("Lunch", TransactionType.EXPENSE, Cash, amount = null, category = null)
    }
}
