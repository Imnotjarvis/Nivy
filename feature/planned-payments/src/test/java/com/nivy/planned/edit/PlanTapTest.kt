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
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormState

/**
 * A test that taps through the editor's real page, opened from the main one: what it sends ([events]),
 * with the page showing what that changes, and what it reads after.
 */
abstract class PlanTapTest : PageTapTest() {
    /** What the page sent, in turn, what the form sends as it is. */
    internal val events = mutableListOf<Any>()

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
        events += if (event is EditPlannedScreenEvent.OnForm) event.event else event
        state = when (event) {
            is EditPlannedScreenEvent.OnForm -> state.withForm { after(event.event) }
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

    private fun ItemFormState.after(event: ItemFormEvent): ItemFormState = when (event) {
        is ItemFormEvent.OnTypeChanged -> copy(type = event.type)
        is ItemFormEvent.OnAmountChanged -> copy(amount = event.amount)
        is ItemFormEvent.OnCategoryChanged -> copy(category = event.category)
        is ItemFormEvent.OnPayWithChanged -> copy(account = event.account, creditCard = event.creditCard)
        is ItemFormEvent.OnToAccountChanged -> copy(toAccount = event.account)
        else -> this
    }

    protected companion object {
        /** The page's first field, its title. */
        const val Title = 0
    }
}
