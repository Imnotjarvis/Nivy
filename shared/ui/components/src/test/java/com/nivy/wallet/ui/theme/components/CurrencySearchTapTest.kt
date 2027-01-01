package com.nivy.wallet.ui.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The search over the currencies, which waits for a tap to be typed in: on any part of it. */
class CurrencySearchTapTest : FingerTest() {
    private var typedIn = false
    private val keyboard = AskedKeyboard()

    @Test
    fun `a tap on the lens is enough to type`() = typesAt { Offset(64f, it.y) }

    @Test
    fun `so is one on the hint's last letter`() = typesAt { part(Hint).at(0.97f) }

    @Test
    fun `so is one after the hint, near the bar's edge`() = typesAt(::barsEdge)

    @Test
    fun `a tap there brings the keyboard back once it's closed, with the field still typed in`() {
        touches({ PhoneWindow { Currencies() } }) {
            val edge = listOf(barsEdge(part(Hint).center))
            touch(edge)
            rest()
            keyboard.asked = 0
            touch(edge)
        }

        keyboard.asked shouldBe 1
    }

    private fun barsEdge(hint: Offset) = Offset(740f, hint.y + 30f)

    // Taps the point [where] says, given the middle of the hint.
    private fun typesAt(where: (Offset) -> Offset) {
        touch({ PhoneWindow { Currencies() } }) { listOf(where(part(Hint).center)) }

        typedIn shouldBe true
    }

    @Composable
    private fun Currencies() = NivyPreview {
        CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
            CurrencyPicker(
                // Once typed in, it was: the field loses the focus as the test ends.
                modifier = Modifier.onFocusChanged { typedIn = typedIn || it.hasFocus },
                selected = NivyCurrency.getDefault(),
                endRoom = 0.dp,
            ) {}
        }
    }

    // How many times the phone's keyboard was asked for.
    private class AskedKeyboard : SoftwareKeyboardController {
        var asked = 0

        override fun show() {
            asked++
        }

        override fun hide() = Unit
    }

    private companion object {
        const val Hint = "Search by code or name"
    }
}
