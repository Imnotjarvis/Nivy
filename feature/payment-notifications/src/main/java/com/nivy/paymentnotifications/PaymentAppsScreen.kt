package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.appearTween
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.component.PageAction
import com.nivy.wallet.ui.component.PanelGap
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.PanelRow
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.ChoiceRow
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon

@Composable
fun BoxWithConstraintsScope.PaymentAppsScreen() {
    val viewModel: PaymentAppsViewModel = screenScopedViewModel()
    PaymentAppsUI(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/** The apps to read: the banks and wallets found on the phone, to tick, and the way to any other. */
@Composable
internal fun BoxWithConstraintsScope.PaymentAppsUI(state: PaymentAppsState, onEvent: (PaymentAppsEvent) -> Unit) {
    val page = state.page
    if (page == null) {
        PanelPage(title = stringResource(R.string.payments_choose_apps)) {}
        return
    }

    var searching by remember { mutableStateOf(false) }
    val none = page.chosen.isEmpty()
    PanelPage(
        title = stringResource(R.string.payments_choose_apps),
        note = stringResource(R.string.payments_choose_apps_note),
        footNote = if (none) stringResource(R.string.payments_no_app) else null,
        foot = { PageAction(page.action(), enabled = !none) { onEvent(PaymentAppsEvent.Save) } },
    ) {
        banks(page, onEvent)
        item(key = "another_app") {
            PanelRow(
                name = stringResource(R.string.payments_another_app),
                note = stringResource(R.string.payments_another_app_note),
                piece = PanelPiece.Alone,
                onClick = { searching = true },
                lead = { NivyIcon(icon = R.drawable.ic_search, size = IconSize.Large) },
            )
        }
    }

    PhoneAppsSheet(
        visible = searching,
        apps = page.all,
        chosen = page.chosen,
        dismiss = { searching = false },
        onChoose = onEvent,
    )
}

@Composable
private fun AppsPage.action(): String = when {
    changing -> stringResource(R.string.save)
    chosen.isEmpty() -> stringResource(R.string.payments_continue)
    else -> pluralStringResource(R.plurals.payments_continue_with, chosen.size, chosen.size)
}

/** The banks and wallets to tick, with room under them; without any, only the room over the next panel. */
private fun LazyListScope.banks(page: AppsPage, onEvent: (PaymentAppsEvent) -> Unit) {
    if (page.listed.isEmpty()) {
        item(key = "gap") { PanelGap() }
        return
    }
    item(key = "banks") { PanelSectionTitle(stringResource(R.string.payments_banks)) }
    items(page.listed, key = { it.packageName }) { app ->
        AppRow(
            app = app,
            chosen = app.packageName in page.chosen,
            onChoose = onEvent,
            modifier = Modifier.animateItem(
                fadeInSpec = appearTween(),
                placementSpec = appearTween(),
                fadeOutSpec = appearTween(),
            ),
        )
    }
    item(key = "gap") { Spacer(Modifier.height(20.dp)) }
}

/** An app to tick, or to untick. */
@Composable
internal fun AppRow(
    app: PhoneApp,
    chosen: Boolean,
    onChoose: (PaymentAppsEvent.Choose) -> Unit,
    modifier: Modifier = Modifier,
) {
    ChoiceRow(
        modifier = modifier,
        text = app.name,
        chosen = chosen,
        role = Role.Checkbox,
        onClick = { onChoose(PaymentAppsEvent.Choose(app.packageName, chosen = !chosen)) },
    )
}
