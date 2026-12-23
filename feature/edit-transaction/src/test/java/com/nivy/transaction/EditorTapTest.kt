package com.nivy.transaction

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import com.nivy.base.model.TransactionType
import com.nivy.domain.RootScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import io.mockk.mockk
import java.time.LocalDate
import java.util.UUID

/**
 * A test that taps through the editor's real page, opened from the main one: what it sends ([events]),
 * with the page showing what that changes, and what it reads after.
 */
abstract class EditorTapTest : PageTapTest() {
    /** What the page sent, in turn. */
    internal val events = mutableListOf<EditTransactionViewEvent>()

    internal var state by mutableStateOf(SampleExpense)

    /** Whether the page is still the one shown. */
    protected val isOpen get() = navigation.currentScreen != MainScreen

    private val navigation = Navigation()

    // Back, as the phone's: the page's own dispatcher, and what's under it leaves the page.
    private val dispatcher = OnBackPressedDispatcher { navigation.back() }

    /** Opens the page on [state], on a new transaction with [screen], and does [steps] in turn. */
    internal fun open(
        state: EditTransactionViewState,
        vararg steps: () -> Unit,
        screen: EditTransactionScreen = Saved,
    ) {
        this.state = state
        navigation.navigateTo(MainScreen)
        navigation.navigateTo(screen)
        val back = BackPressed(dispatcher)
        tapThrough(*steps) {
            CompositionLocalProvider(
                LocalOnBackPressedDispatcherOwner provides back,
                LocalContext provides PickingActivity(LocalContext.current),
            ) {
                OnPhone {
                    NavigationRoot(navigation) {
                        Editor(state = this@EditorTapTest.state, screen = screen, onEvent = ::onEvent)
                    }
                }
            }
        }
    }

    /** Presses the phone's Back. */
    protected fun pressBack(): () -> Unit = { dispatcher.onBackPressed() }

    /** Taps the number keys one after another, "12.50+30". */
    protected fun keys(keys: String): Array<() -> Unit> = keys.map { tap(it.toString()) }.toTypedArray()

    // What the view model makes of an event, for the page to show it.
    private fun onEvent(event: EditTransactionViewEvent) {
        events += event
        state = when (event) {
            is EditTransactionViewEvent.OnAmountChanged -> state.copy(amount = event.newAmount)
            is EditTransactionViewEvent.OnCategoryChanged -> state.copy(category = event.newCategory)
            is EditTransactionViewEvent.OnToAccountChanged -> state.copy(toAccount = event.newAccount)
            is EditTransactionViewEvent.OnPayWithChanged -> state.copy(
                account = event.account,
                creditCard = event.creditCard,
                charge = SampleCharge.takeIf { event.creditCard != null },
                currency = event.account.asset.code,
            )
            else -> state
        }
    }

    /** The activity, whose date picker picks the day after the one it opens on. */
    private class PickingActivity(base: Context) : ContextWrapper(base), RootScreen by mockk() {
        override fun pickDate(
            initialDate: LocalDate?,
            minDate: LocalDate?,
            maxDate: LocalDate?,
            onPicked: (LocalDate) -> Unit,
        ) = onPicked(checkNotNull(initialDate).plusDays(1))
    }

    private class BackPressed(override val onBackPressedDispatcher: OnBackPressedDispatcher) :
        OnBackPressedDispatcherOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    internal companion object {
        val Saved = EditTransactionScreen(initialTransactionId = UUID(0, 1), type = TransactionType.EXPENSE)
        val New = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)

        /** The page's first field, its title. */
        const val Title = 0
    }
}
