package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Settings' row for the payments added from notifications: whether they are, and the page it opens. */
class PaymentsRowTest : PageTapTest() {
    private val nav = Navigation().apply { navigateTo(SettingsScreen) }

    // A screen's view models are kept beside its activity's, so there has to be one. Nothing here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `it says whether payments are added, or that they no longer are, and opens their page`() {
        mapOf(
            PaymentsFromNotifications.Off to "Off",
            PaymentsFromNotifications.On to "On",
            PaymentsFromNotifications.Stopped to "Stopped",
        ).forEach { (payments, said) ->
            onSettings(payments)
            words shouldContain said
        }

        // when
        onSettings(PaymentsFromNotifications.Off, tap(Row))

        // then
        nav.currentScreen shouldBe PaymentNotificationsScreen
    }

    @Test
    fun `a phone that can't have them has no row for them`() {
        onSettings(payments = null)

        words shouldNotContain Row
        words shouldContain "Phone keypad"
    }

    private fun onSettings(payments: PaymentsFromNotifications?, vararg steps: () -> Unit) =
        tapThrough(*steps, phone = phoneAt2x(height = 6_700)) {
            NivyPreview {
                CompositionLocalProvider(
                    LocalViewModelStoreOwner provides activity,
                    LocalContext provides ActivityStandIn(LocalContext.current),
                ) {
                    NavigationRoot(nav) {
                        BoxWithConstraints {
                            UI(state = SampleSettingsState.copy(paymentsFromNotifications = payments), onEvent = {})
                        }
                    }
                }
            }
        }

    private companion object {
        const val Row = "Payments from notifications"
    }
}
