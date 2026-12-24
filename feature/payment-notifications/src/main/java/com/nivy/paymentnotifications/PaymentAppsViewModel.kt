package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentSourcesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentAppsScreen
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Which apps' notifications are read: only what's kept with Save changes anything. */
@Stable
@HiltViewModel
class PaymentAppsViewModel @Inject constructor(
    private val phoneApps: PhoneApps,
    private val paymentSourcesUseCase: PaymentSourcesUseCase,
    private val paymentNotificationActions: PaymentNotificationActions,
    private val userWrites: UserWrites,
    private val nav: Navigation,
) : ComposeViewModel<PaymentAppsState, PaymentAppsEvent>() {
    private var page by mutableStateOf<AppsPage?>(null)
    private var saving: Job? = null

    @Composable
    override fun uiState(): PaymentAppsState {
        // Not read again over what's been ticked since.
        LaunchedEffect(Unit) {
            if (page == null) page = read()
        }
        return PaymentAppsState(page)
    }

    override fun onEvent(event: PaymentAppsEvent) {
        when (event) {
            is PaymentAppsEvent.Choose -> page = page?.withChoice(event)
            PaymentAppsEvent.Save -> save()
        }
    }

    // One chosen before stays, though it's no longer on the phone: it may only be off it for now.
    private suspend fun read(): AppsPage {
        val all = phoneApps.all()
        val chosen = paymentSourcesUseCase.load().map { PhoneApp(it.packageName, it.name) }
        val chosenNames = chosen.mapTo(HashSet()) { it.packageName }
        val onPhone = all.filter { it.packageName in KnownBanks || it.packageName in chosenNames }
        return AppsPage(
            listed = (onPhone + chosen).distinctBy { it.packageName }.byName().toImmutableList(),
            all = all.toImmutableList(),
            chosen = chosenNames.toImmutableSet(),
            changing = chosen.isNotEmpty(),
        )
    }

    private fun AppsPage.withChoice(choice: PaymentAppsEvent.Choose): AppsPage {
        val app = choice.packageName
        val picked = all.filter { choice.chosen && it.packageName == app }
        return copy(
            listed = (listed + picked).distinctBy { it.packageName }.byName().toImmutableList(),
            chosen = (if (choice.chosen) chosen + app else chosen - app).toImmutableSet(),
        )
    }

    private fun save() {
        val page = page ?: return
        if (page.chosen.isEmpty() || saving?.isActive == true) return
        val apps = page.listed.filter { it.packageName in page.chosen }.associate { it.packageName to it.name }
        saving = viewModelScope.launch {
            // Whole, though the page is left before it ends: the first apps chosen are read from then on.
            val saved = withContext(NonCancellable) {
                userWrites.save(R.string.msg_change_not_saved) {
                    paymentNotificationActions.choose(apps)
                    if (!page.changing) paymentNotificationActions.turnOn()
                }
            }
            if (saved) nav.backFrom(PaymentAppsScreen)
        }
    }
}
