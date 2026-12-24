package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import com.nivy.ui.ComposeViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Not written yet, as [PaymentNotificationsViewModel]. */
@HiltViewModel
class PaymentAppsViewModel @Inject constructor() : ComposeViewModel<PaymentAppsState, PaymentAppsEvent>() {

    @Composable
    override fun uiState() = PaymentAppsState(page = null)

    override fun onEvent(event: PaymentAppsEvent) = Unit
}
