package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview

/** A test that taps the pages of the payments from notifications, for what a tap sends and where it goes. */
abstract class PaymentsTapTest : PageTapTest() {
    protected val nav = Navigation().apply { navigateTo(PaymentNotificationsScreen) }

    // A screen's view models are kept beside its activity's, so there has to be one. No page here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    /** Draws [page] on a phone as tall as all of it, and does [steps] in turn. */
    protected fun on(vararg steps: () -> Unit, page: @Composable BoxWithConstraintsScope.() -> Unit) =
        tapThrough(*steps, phone = phoneAt2x(height = 3_300)) {
            PhoneWindow {
                NivyPreview(timeProvider = PaymentsSample.Now) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                        NavigationRoot(nav) { BoxWithConstraints(content = page) }
                    }
                }
            }
        }
}
