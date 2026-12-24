package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import com.nivy.ui.ComposeViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Not written yet, as [PaymentNotificationsViewModel]. */
@HiltViewModel
class PaymentsCaughtViewModel @Inject constructor() : ComposeViewModel<PaymentsCaughtState, PaymentsCaughtEvent>() {

    @Composable
    override fun uiState() = PaymentsCaughtState(page = null)

    override fun onEvent(event: PaymentsCaughtEvent) = Unit
}
