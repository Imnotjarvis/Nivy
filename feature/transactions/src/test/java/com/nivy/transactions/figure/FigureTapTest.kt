package com.nivy.transactions.figure

import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a tap on a figure's page opens. */
class FigureTapTest : PageTapTest() {
    private val nav = Navigation().apply { navigateTo(FigureSample.Fixed) }
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `a payment still planned opens itself`() {
        // when
        tapThrough(tap("Electricity")) {
            NivyPreview(timeProvider = FigureSample.November9) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                    NavigationRoot(nav) { FigureUi(screen = FigureSample.Fixed, state = FigureSample.FixedState) }
                }
            }
        }

        // then
        words shouldContain "160.55\u00A0EUR of it is still planned"
        val electricity = checkNotNull(FigureSample.FixedState.content).planned.last()
        (nav.currentScreen as EditTransactionScreen).initialTransactionId shouldBe electricity.id?.value
    }
}
