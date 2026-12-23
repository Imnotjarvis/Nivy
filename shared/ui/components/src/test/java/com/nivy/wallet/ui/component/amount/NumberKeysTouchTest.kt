package com.nivy.wallet.ui.component.amount

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The keys an amount is typed with, under a finger: what each touch types, in silence as all typing is. */
class NumberKeysTouchTest : FingerTest() {
    private val typed = mutableListOf<AmountKey>()

    @Test
    fun `a tap types its key once`() {
        // when
        touches({ Keys() }) {
            listOf("7", "÷", ".", "Backspace").forEach { key ->
                touch(listOf(part(key).center))
                rest()
            }
        }

        // then
        typed shouldBe listOf(
            AmountKey.Digit(7),
            AmountKey.Sign.DividedBy,
            AmountKey.Separator,
            AmountKey.Backspace,
        )
        felt.shouldBeEmpty()
    }

    @Test
    fun `backspace held clears, and takes nothing more away as it's let go`() {
        // when: held where it is, for longer than a tap
        touch({ Keys() }) { List(2) { part("Backspace").center } }

        // then
        typed shouldBe listOf(AmountKey.Clear)
        felt.shouldBeEmpty()
    }

    // The keys ask the app for a setting of their own, which a preview doesn't have.
    @Composable
    private fun Keys() = NivyPreview {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            NumberKeys(onKey = { typed += it })
        }
    }
}
