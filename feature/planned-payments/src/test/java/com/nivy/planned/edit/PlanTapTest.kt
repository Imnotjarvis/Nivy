package com.nivy.planned.edit

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack

/**
 * A test that taps through the editor's real page, opened from the main one: what it sends ([events]),
 * with the page showing what that changes, and what it reads after.
 */
abstract class PlanTapTest : PageTapTest() {
    /** What the page sent, in turn. */
    internal val events = mutableListOf<EditPlannedScreenEvent>()

    internal var state by mutableStateOf(SampleRent)

    /** Whether the page is still the one shown. */
    protected val isOpen get() = navigation.currentScreen != MainScreen

    private val navigation = Navigation()

    private val back = TestBack()

    private var locked by mutableStateOf(false)

    /** Opens the page on [state], on a new plan with [screen], and does [steps] in turn. */
    internal fun open(
        state: EditPlannedScreenState,
        vararg steps: () -> Unit,
        screen: EditPlannedScreen = SavedPlan,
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
                                Editor(state = this@PlanTapTest.state, screen = screen, onEvent = ::onEvent)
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
    private fun onEvent(event: EditPlannedScreenEvent) {
        events += event
        state = when (event) {
            is EditPlannedScreenEvent.OnSetTransactionType -> state.copy(transactionType = event.newTransactionType)
            is EditPlannedScreenEvent.OnAmountChanged -> state.copy(amount = event.newAmount)
            is EditPlannedScreenEvent.OnCategoryChanged -> state.copy(category = event.newCategory)
            is EditPlannedScreenEvent.OnPayWithChanged ->
                state.copy(account = event.account, creditCard = event.creditCard)
            is EditPlannedScreenEvent.OnToAccountChanged -> state.copy(toAccount = event.newAccount)
            is EditPlannedScreenEvent.OnAutomaticChanged -> state.copy(automatic = event.automatic)
            is EditPlannedScreenEvent.OnRuleChanged -> state.copy(
                startDate = event.schedule.startDate,
                intervalN = event.schedule.intervalN,
                intervalType = event.schedule.intervalType,
                oneTime = event.schedule.oneTime,
                endDate = event.schedule.endDate,
            )
            else -> state
        }
    }

    protected companion object {
        /** The page's first field, its title. */
        const val Title = 0
    }
}
