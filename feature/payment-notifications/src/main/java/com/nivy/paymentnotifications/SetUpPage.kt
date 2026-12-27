package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.domain.notification.PaymentSource
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentAppsScreen
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.component.PanelGap
import com.nivy.wallet.ui.component.PanelPage
import com.nivy.wallet.ui.component.PanelRow
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.SettingRow
import com.nivy.wallet.ui.component.SettingSwitchRow
import com.nivy.wallet.ui.component.panel
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.edit.core.AccountSheet
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.formatInt
import com.nivy.wallet.utils.keptAmount

/**
 * How it's going, once the apps are chosen: whether it listens and what to do when it doesn't, the last
 * 30 days, and what each app pays from.
 */
@Composable
internal fun BoxWithConstraintsScope.SetUp(
    page: PaymentsPage.SetUp,
    listState: LazyListState = rememberLazyListState(),
    onEvent: (PaymentNotificationsEvent) -> Unit,
) {
    val nav = navigation()
    // The key of the source whose account is being chosen.
    var choosing by remember { mutableStateOf<String?>(null) }

    PanelPage(title = stringResource(R.string.payments_title), listState = listState) {
        item { PanelGap() }
        panel(page.rows(), key = { it }) { row, piece -> SetUpRow(row, page, piece, onEvent) }

        item { PanelSectionTitle(stringResource(R.string.payments_last_days)) }
        item { LastDaysRow(page) { nav.navigateTo(PaymentsCaughtScreen) } }

        item {
            PanelSectionTitle(
                text = stringResource(R.string.payments_your_apps),
                note = stringResource(R.string.payments_your_apps_note),
            )
        }
        sources(page, nav) { choosing = it }
    }

    AccountOf(page, page.sources.find { it.key == choosing }, onEvent) { choosing = null }
}

@Composable
private fun SetUpRow(
    row: SetUpRow,
    page: PaymentsPage.SetUp,
    piece: PanelPiece,
    onEvent: (PaymentNotificationsEvent) -> Unit,
) = when (row) {
    SetUpRow.AddPayments -> SettingSwitchRow(
        icon = R.drawable.ic_card,
        name = stringResource(R.string.payments_add),
        description = page.listeningText(),
        failed = page.on && (!page.access || page.listening == false),
        on = page.on,
        piece = piece,
        onChange = { onEvent(PaymentNotificationsEvent.SetOn(it)) },
    )

    SetUpRow.AllowIt -> SettingRow(
        icon = R.drawable.ic_key,
        name = stringResource(R.string.payments_allow),
        description = stringResource(R.string.payments_allow_note),
        piece = piece,
        onClick = { onEvent(PaymentNotificationsEvent.OpenAccess) },
    )

    SetUpRow.GreySwitch -> SettingRow(
        icon = R.drawable.ic_toggle,
        name = stringResource(R.string.payments_grey_switch),
        description = stringResource(R.string.payments_grey_switch_note),
        piece = piece,
        onClick = { onEvent(PaymentNotificationsEvent.OpenAppInfo) },
    )

    SetUpRow.KeepAwake -> SettingRow(
        icon = R.drawable.ic_battery_charging,
        name = stringResource(R.string.payments_keep_awake),
        description = stringResource(
            if (page.samsung) R.string.payments_keep_awake_samsung else R.string.payments_keep_awake_other
        ),
        piece = piece,
        onClick = { onEvent(PaymentNotificationsEvent.KeepAwake) },
    )

    SetUpRow.Access -> SettingRow(
        icon = R.drawable.ic_key,
        name = stringResource(R.string.payments_access),
        description = stringResource(R.string.payments_access_note),
        piece = piece,
        onClick = { onEvent(PaymentNotificationsEvent.OpenAccess) },
    )

    SetUpRow.TellEachTime -> SettingSwitchRow(
        icon = R.drawable.ic_bell,
        name = stringResource(R.string.payments_tell),
        description = stringResource(R.string.payments_tell_note),
        on = page.tellEachTime,
        piece = piece,
        onChange = { onEvent(PaymentNotificationsEvent.SetTellEachTime(it)) },
    )

    SetUpRow.TryIt -> SettingRow(
        icon = R.drawable.ic_zap,
        name = stringResource(R.string.payments_try),
        description = tryItText(page.tryIt),
        failed = page.tryIt == TryIt.NotHeard || page.tryIt == TryIt.NeedsPermission,
        piece = piece,
        onClick = { onEvent(PaymentNotificationsEvent.TryIt) },
    )
}

/** Whether it's listening, over when it last heard from the apps, or why it can't. */
@Composable
@ReadOnlyComposable
private fun PaymentsPage.SetUp.listeningText(): String = when {
    !on -> stringResource(R.string.payments_off)
    !access -> stringResource(R.string.payments_not_listening) + "\n" + stringResource(R.string.payments_no_access)
    else -> stringResource(
        when (listening) {
            true -> R.string.payments_listening
            false -> R.string.payments_not_listening
            null -> R.string.payments_checking
        }
    ) + "\n" + heardText(heardAt)
}

@Composable
@ReadOnlyComposable
private fun tryItText(tryIt: TryIt?): String = when (tryIt) {
    null -> stringResource(R.string.payments_try_note)
    TryIt.Waiting -> stringResource(R.string.payments_try_waiting)
    TryIt.Read -> stringResource(
        R.string.payments_try_read,
        keptAmount(MadeUpPayment.Amount, MadeUpPayment.Currency, AmountKind.Spending),
        stringResource(R.string.payments_try_shop),
    )

    TryIt.NotHeard -> stringResource(R.string.payments_try_not_heard)
    TryIt.NeedsPermission -> stringResource(R.string.payments_try_no_permission)
}

/** How many payments were added and how many weren't; a tap opens them. */
@Composable
private fun LastDaysRow(page: PaymentsPage.SetUp, onClick: () -> Unit) {
    PanelRow(
        name = stringResource(R.string.payments_list),
        note = if (page.notAdded == 0) null else stringResource(R.string.payments_not_added, count(page.notAdded)),
        value = if (page.added == 0 && page.notAdded == 0) {
            stringResource(R.string.payments_none)
        } else {
            stringResource(R.string.payments_added, count(page.added))
        },
        piece = PanelPiece.Alone,
        onClick = onClick,
    )
}

/** What each app, or each card seen in a wallet, pays from, and the way to other apps. */
private fun LazyListScope.sources(page: PaymentsPage.SetUp, nav: Navigation, onChoose: (String) -> Unit) {
    // The last, without a source, changes the apps.
    panel(page.sources + null, key = { it?.key ?: ChangeApps }) { source, piece ->
        if (source == null) {
            PanelRow(
                name = stringResource(R.string.payments_change_apps),
                piece = piece,
                onClick = { nav.navigateTo(PaymentAppsScreen) },
            )
        } else {
            PanelRow(
                name = source.name,
                note = source.card?.let { stringResource(R.string.payments_card, it) },
                value = source.paidFrom?.name ?: stringResource(R.string.choose),
                piece = piece,
                onClick = { onChoose(source.key) },
            )
        }
    }
}

/** What tells it from the others of the page: a card's last digits, or the app. */
private val PaymentSource.key: String get() = card ?: packageName

/**
 * The sheet the account [source] pays from is chosen on, and over it the dialog that makes a new one. The
 * account shown can be a guess: a tap on it says that it's right, so it's a choice too.
 */
@Composable
private fun BoxWithConstraintsScope.AccountOf(
    page: PaymentsPage.SetUp,
    source: PaymentSource?,
    onEvent: (PaymentNotificationsEvent) -> Unit,
    dismiss: () -> Unit,
) {
    fun choose(account: Account, card: CreditCard?) {
        if (source != null) onEvent(PaymentNotificationsEvent.ChooseAccount(source, account, card))
    }
    var newAccount by remember { mutableStateOf<AccountModalData?>(null) }

    AccountSheet(
        visible = source != null,
        title = source?.card?.let { stringResource(R.string.payments_card, it) } ?: source?.name.orEmpty(),
        accounts = page.accounts,
        account = source?.paidFrom?.account,
        creditCard = source?.paidFrom?.creditCard,
        onChoose = ::choose,
        onKeep = { source?.paidFrom?.let { choose(it.account, it.creditCard) } },
        onAddAccount = {
            newAccount = AccountModalData(account = null, baseCurrency = page.baseCurrency, balance = 0.0)
        },
        dismiss = dismiss,
    )

    AccountModal(
        modal = newAccount,
        onCreateAccount = { onEvent(PaymentNotificationsEvent.CreateAccount(it)) },
        onEditAccount = { _, _, _ -> },
        dismiss = { newAccount = null },
    )
}

internal fun count(number: Int): String = formatInt(number.toLong())

private const val ChangeApps = "change_apps"
