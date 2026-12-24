package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import com.nivy.ui.ComposeViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Not written yet: the page shows only its title, and nothing leads to it while Settings leaves its row out. */
@HiltViewModel
class PaymentNotificationsViewModel @Inject constructor() :
    ComposeViewModel<PaymentNotificationsState, PaymentNotificationsEvent>() {

    @Composable
    override fun uiState() = PaymentNotificationsState(page = null)

    override fun onEvent(event: PaymentNotificationsEvent) = Unit
}
