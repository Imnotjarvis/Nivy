package com.nivy.transaction

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack
import com.nivy.ui.testing.TestDateTimePicker
import com.nivy.ui.time.LocalDateTimePicker
import java.time.LocalTime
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

    private val back = TestBack()

    // The day after the one it opens on, and a quarter to seven in the evening.
    private val picker = TestDateTimePicker(time = LocalTime.of(18, 45)) { checkNotNull(it).plusDays(1) }

    private var locked by mutableStateOf(false)

    /** Opens the page on [state], on a new transaction with [screen], and does [steps] in turn. */
    internal fun open(
        state: EditTransactionViewState,
        vararg steps: () -> Unit,
        screen: EditTransactionScreen = Saved,
    ) {
        this.state = state
        navigation.navigateTo(MainScreen)
        navigation.navigateTo(screen)
        tapThrough(*steps) {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides back) {
                OnPhone {
                    val kept = retainManagedRetainedValuesStore()
                    if (!locked) {
                        LocalRetainedValuesStoreProvider(kept) {
                            NavigationRoot(navigation) {
                                CompositionLocalProvider(LocalDateTimePicker provides picker) {
                                    Editor(state = this@EditorTapTest.state, screen = screen, onEvent = ::onEvent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Presses the phone's Back. */
    protected fun pressBack(): () -> Unit = back::letGo

    /** Locks the app over the page, which leaves the screen, or unlocks it. */
    protected fun lock(lock: Boolean): () -> Unit = { locked = lock }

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

    internal companion object {
        val Saved = EditTransactionScreen(initialTransactionId = UUID(0, 1), type = TransactionType.EXPENSE)
        val New = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)

        /** The page's first field, its title. */
        const val Title = 0
    }
}
