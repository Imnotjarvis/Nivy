package com.nivy.paymentnotifications

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nivy.navigation.PaymentAppsScreen
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.ui.rememberPageListState
import com.nivy.wallet.rootScreen
import com.nivy.wallet.ui.component.PageAction
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.PanelRow
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.panel
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon

@Composable
fun BoxWithConstraintsScope.PaymentNotificationsScreen() {
    val viewModel: PaymentNotificationsViewModel = screenScopedViewModel()
    LifecycleResumeEffect(viewModel) {
        viewModel.onShown()
        onPauseOrDispose { viewModel.onHidden() }
    }
    val rootScreen = rootScreen()
    PaymentNotificationsUI(
        state = viewModel.uiState(),
        onEvent = { viewModel.onEvent(PaymentsPageEvent(rootScreen, it)) },
    )
}

/** The payments added from notifications: what it does, until apps are chosen, then how it's going. */
@Composable
internal fun BoxWithConstraintsScope.PaymentNotificationsUI(
    state: PaymentNotificationsState,
    onEvent: (PaymentNotificationsEvent) -> Unit,
) {
    val nav = navigation()
    // Back from the apps or from the last 30 days, the page is where it was left.
    val listState = rememberPageListState(
        key = "payment_notifications",
        covered = { nav.isOpen(PaymentNotificationsScreen) },
    )
    when (val page = state.page) {
        null -> PanelPage(title = stringResource(R.string.payments_title)) {}
        PaymentsPage.FirstTime -> FirstTime()
        is PaymentsPage.SetUp -> SetUp(page, listState, onEvent)
    }
}

/** What it reads and what leaves the phone, before any app is chosen. */
@Composable
private fun FirstTime() {
    val nav = navigation()
    PanelPage(
        title = stringResource(R.string.payments_title),
        note = stringResource(R.string.payments_what),
        footNote = stringResource(R.string.payments_warning),
        foot = { PageAction(stringResource(R.string.payments_choose_apps)) { nav.navigateTo(PaymentAppsScreen) } },
    ) {
        Facts.forEach { (title, facts) ->
            item { PanelSectionTitle(stringResource(title)) }
            panel(facts) { fact, piece ->
                PanelRow(
                    name = stringResource(fact.name),
                    note = stringResource(fact.note),
                    piece = piece,
                    lead = { NivyIcon(icon = fact.icon, size = IconSize.Large) },
                )
            }
        }
    }
}

private class Fact(@param:DrawableRes val icon: Int, @param:StringRes val name: Int, @param:StringRes val note: Int)

private val Facts = listOf(
    R.string.payments_reads to listOf(
        Fact(R.drawable.ic_filter, R.string.payments_reads_chosen, R.string.payments_reads_chosen_note),
        Fact(R.drawable.ic_check, R.string.payments_reads_saved, R.string.payments_reads_saved_note),
    ),
    R.string.payments_leaves to listOf(
        Fact(R.drawable.ic_shield, R.string.payments_leaves_nothing, R.string.payments_leaves_nothing_note),
        Fact(R.drawable.ic_bot, R.string.payments_leaves_insights, R.string.payments_leaves_insights_note),
    ),
)
