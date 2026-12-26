package com.nivy.wallet.ui.edit.core

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Where an editor's × leads. */
class ToolbarCloseTapTest : PageTapTest() {
    private val navigation = Navigation()

    // Holds what each page keeps, as the activity does.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `it goes back to the page the editor opened over`() {
        // given
        navigation.navigateTo(MainScreen)
        navigation.navigateTo(PlannedPaymentsScreen)

        // when
        openAndClose()

        // then
        navigation.currentScreen shouldBe PlannedPaymentsScreen
    }

    @Test
    fun `from a widget or a shortcut, with nothing under the editor, it goes to the main page`() {
        // when
        openAndClose()

        // then
        navigation.currentScreen shouldBe MainScreen
    }

    private fun openAndClose() {
        navigation.navigateTo(Editor)
        tapThrough(tapNamed("Close")) { App() }
    }

    @Composable
    private fun App() = NivyPreview {
        CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
            NavigationRoot(navigation) { screen ->
                if (screen == Editor) {
                    Toolbar(
                        type = TransactionType.EXPENSE,
                        initialTransactionId = null,
                        onDeleteTrnModal = {},
                        onChangeTransactionTypeModal = {},
                    )
                } else {
                    Text("Another page")
                }
            }
        }
    }

    private companion object {
        val Editor = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)
    }
}
