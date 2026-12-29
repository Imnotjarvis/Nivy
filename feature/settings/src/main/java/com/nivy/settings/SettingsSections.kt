package com.nivy.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.data.insights.InsightsSettings
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.navigation.ExchangeRatesScreen
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.domain.logic.notification.TransactionReminderScheduler
import com.nivy.wallet.rootScreen
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.SettingRow
import com.nivy.wallet.ui.component.SettingSwitchRow
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.costInDollars
import java.time.Instant

// Settings' sections, top to bottom, each a title and a panel of rows.

/** The base currency and its rates, how months, dates and numbers go, and how transfers count. */
@Composable
internal fun MoneyAndDatesSection(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    onChooseCurrency: () -> Unit,
    onChooseStartDay: () -> Unit,
    onChooseDateFormat: () -> Unit,
    onChooseNumberFormat: () -> Unit,
) {
    val nav = navigation()
    Column {
        PanelSectionTitle(stringResource(R.string.money_and_dates))
        SettingRow(
            icon = R.drawable.ic_currency,
            name = stringResource(R.string.currency),
            value = state.currencyCode,
            piece = First,
            onClick = onChooseCurrency,
        )
        SettingRow(
            icon = R.drawable.ic_exchange_rates,
            name = stringResource(R.string.exchange_rates),
            piece = PanelPiece.Middle,
        ) {
            nav.navigateTo(ExchangeRatesScreen)
        }
        SettingRow(
            icon = R.drawable.ic_calendar,
            name = stringResource(R.string.month_starts_on),
            value = stringResource(R.string.day_of_month, state.startDateOfMonth.toString()),
            piece = PanelPiece.Middle,
            onClick = onChooseStartDay,
        )
        SettingRow(
            icon = R.drawable.ic_calendar_days,
            name = stringResource(R.string.date_format),
            value = state.dateFormat.example(),
            piece = PanelPiece.Middle,
            onClick = onChooseDateFormat,
        )
        SettingRow(
            icon = R.drawable.ic_number_format,
            name = stringResource(R.string.number_format),
            value = state.numberFormat.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseNumberFormat,
        )
        SettingSwitchRow(
            icon = R.drawable.ic_transfer,
            name = stringResource(R.string.count_transfers),
            description = stringResource(R.string.count_transfers_description),
            on = state.treatTransfersAsIncomeExpense,
            piece = Last,
            onChange = { onEvent(SettingsEvent.SetTransfersAsIncomeExpense(it)) },
        )
    }
}

/** How the app looks: its theme, colors and shapes, and how much its lists show. */
@Composable
internal fun AppearanceSection(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    onChooseTheme: () -> Unit,
    onChooseColors: () -> Unit,
    onChooseColorStrength: () -> Unit,
    onChooseCornerRadius: () -> Unit,
    onChooseBottomBar: () -> Unit,
) {
    Column {
        PanelSectionTitle(stringResource(R.string.appearance))
        SettingRow(
            icon = state.currentTheme.icon,
            name = stringResource(R.string.theme),
            value = state.currentTheme.label(),
            piece = First,
            onClick = onChooseTheme,
        )
        SettingRow(
            icon = R.drawable.ic_palette,
            name = stringResource(R.string.colors),
            value = colorsValue(),
            piece = PanelPiece.Middle,
            onClick = onChooseColors,
        )
        SettingRow(
            icon = R.drawable.ic_blend,
            name = stringResource(R.string.color_strength),
            description = stringResource(R.string.color_strength_description),
            value = ColorMode.strength.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseColorStrength,
        )
        SettingRow(
            icon = R.drawable.ic_corner_radius,
            name = stringResource(R.string.corner_radius),
            value = cornerRadiusValue(AppCornerRadius.setting),
            piece = PanelPiece.Middle,
            onClick = onChooseCornerRadius,
        )
        SettingRow(
            icon = R.drawable.ic_bottom_bar,
            name = stringResource(R.string.bottom_bar),
            value = AppBottomBar.style.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseBottomBar,
        )
        for (feature in AppearanceFeatures) {
            val piece = if (feature == AppearanceFeatures.last()) Last else PanelPiece.Middle
            FeatureRow(feature, piece, state, onEvent)
        }
    }
}

/**
 * The payments added from notifications, where the phone can have them, how the amount's keypad is laid
 * out, and whether a title can be picked from those used before.
 */
@Composable
internal fun AddingTransactionsSection(state: SettingsState, onEvent: (SettingsEvent) -> Unit) {
    val nav = navigation()
    val payments = state.paymentsFromNotifications
    Column {
        PanelSectionTitle(stringResource(R.string.adding_transactions))
        if (payments != null) {
            SettingRow(
                icon = R.drawable.ic_card,
                name = stringResource(R.string.payments_title),
                description = stringResource(R.string.payments_setting_description),
                value = stringResource(payments.label),
                piece = First,
                onClick = { nav.navigateTo(PaymentNotificationsScreen) },
            )
        }
        FeatureRow(SettingFeature.PhoneKeypad, if (payments != null) PanelPiece.Middle else First, state, onEvent)
        FeatureRow(SettingFeature.TitleSuggestions, Last, state, onEvent)
    }
}

/**
 * The lock, and whether amounts are hidden and which. "Lock after leaving" is there while Lock app is
 * on, or "Set a screen lock" on a phone without one: once the settings are [loaded][SettingsState.loaded],
 * switching Lock app opens and closes it in place, the rows under it following; before, as they're read,
 * it's drawn at once.
 */
@Composable
internal fun PrivacySection(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    onChooseLockDelay: () -> Unit,
    onChooseAmountsToHide: () -> Unit,
) {
    val rootScreen = rootScreen()
    val asksNothing = state.lockApp && !state.hasScreenLock
    Column {
        PanelSectionTitle(stringResource(R.string.privacy))
        SettingSwitchRow(
            icon = R.drawable.ic_fingerprint,
            name = stringResource(R.string.lock_app),
            description = stringResource(
                if (asksNothing) R.string.lock_app_no_screen_lock else R.string.lock_app_description
            ),
            failed = asksNothing,
            on = state.lockApp,
            piece = First,
            onChange = { onEvent(SettingsEvent.SetLockApp(it)) },
        )
        key(if (state.loaded) null else state.lockApp) {
            AnimatedVisibility(visible = state.lockApp, enter = openInPlace(), exit = closeInPlace()) {
                if (state.hasScreenLock) {
                    SettingRow(
                        icon = R.drawable.ic_hourglass,
                        name = stringResource(R.string.lock_after_leaving),
                        value = state.lockDelay.label(),
                        piece = PanelPiece.Middle,
                        onClick = onChooseLockDelay,
                    )
                } else {
                    SettingRow(
                        icon = R.drawable.ic_key,
                        name = stringResource(R.string.set_screen_lock),
                        piece = PanelPiece.Middle,
                        onClick = { onEvent(SettingsEvent.OpenScreenLock(rootScreen)) },
                    )
                }
            }
        }
        SettingSwitchRow(
            icon = R.drawable.ic_hide,
            name = stringResource(R.string.hide_amounts),
            description = stringResource(R.string.hide_amounts_description),
            on = state.hideAmounts,
            piece = PanelPiece.Middle,
            onChange = { onEvent(SettingsEvent.SetHideAmounts(it)) },
        )
        SettingRow(
            icon = R.drawable.ic_list_checks,
            name = stringResource(R.string.what_it_hides),
            value = state.amountsToHide.label(),
            piece = Last,
            onClick = onChooseAmountsToHide,
        )
    }
}

/**
 * Insights' OpenRouter key, said only to be there or not, never shown, and the model it asks, by
 * its short name, each of which opens its sheet; then, once a key is added, what it was charged this
 * month ([spent]), for all it's used for, by the app or not.
 */
@Composable
internal fun InsightsSection(
    keyAdded: Boolean,
    model: String,
    spent: InsightsSpent,
    onChooseKey: () -> Unit,
    onChooseModel: () -> Unit,
) {
    Column {
        PanelSectionTitle(stringResource(R.string.insights))
        SettingRow(
            icon = R.drawable.ic_key,
            name = stringResource(R.string.insights_openrouter_key),
            description = stringResource(R.string.insights_key_description),
            value = stringResource(if (keyAdded) R.string.insights_key_added else R.string.insights_key_not_added),
            piece = First,
            onClick = onChooseKey,
        )
        SettingRow(
            icon = R.drawable.ic_bot,
            name = stringResource(R.string.insights_model),
            value = InsightsSettings.shortName(model),
            piece = if (spent == InsightsSpent.NoKey) Last else PanelPiece.Middle,
            onClick = onChooseModel,
        )
        if (spent != InsightsSpent.NoKey) {
            SettingRow(
                icon = R.drawable.ic_coins,
                name = stringResource(R.string.insights_spent_month),
                description = stringResource(
                    if (spent == InsightsSpent.NotKnown) {
                        R.string.insights_failed
                    } else {
                        R.string.insights_spent_month_description
                    }
                ),
                value = (spent as? InsightsSpent.Known)?.let { costInDollars(it.dollars, AmountKind.Spending) },
                piece = Last,
            )
        }
    }
}

/**
 * The daily reminder, and when it comes, in the phone's 12 or 24 hours. While it's on and Android blocks it,
 * "Allow notifications" is under it, opening and closing as Privacy's row under Lock app does.
 */
@Composable
internal fun NotificationsSection(state: SettingsState, onEvent: (SettingsEvent) -> Unit) {
    val time = with(LocalTimeFormatter.current) { TransactionReminderScheduler.ReminderTime.format() }
    val rootScreen = rootScreen()
    val blocked = state.showNotifications && !state.showsReminder
    val allowing = remember(if (state.loaded) null else blocked) { MutableTransitionState(blocked) }
    allowing.targetState = blocked
    Column {
        PanelSectionTitle(stringResource(R.string.notifications))
        SettingSwitchRow(
            icon = R.drawable.ic_bell,
            name = stringResource(R.string.daily_reminder),
            description = if (blocked) {
                stringResource(R.string.daily_reminder_blocked)
            } else {
                stringResource(R.string.daily_reminder_description, time)
            },
            failed = blocked,
            on = state.showNotifications,
            // As the row under it closes, the two are still one panel.
            piece = if (allowing.currentState || allowing.targetState) First else PanelPiece.Alone,
            onChange = { onEvent(SettingsEvent.SetShowNotifications(it, rootScreen)) },
        )
        AnimatedVisibility(visibleState = allowing, enter = openInPlace(), exit = closeInPlace()) {
            SettingRow(
                icon = R.drawable.ic_key,
                name = stringResource(R.string.allow_notifications),
                piece = Last,
                onClick = { onEvent(SettingsEvent.AllowReminder(rootScreen)) },
            )
        }
    }
}

/**
 * The backups, by themselves every week and by hand, then what else comes in and goes out: an import,
 * and a CSV of the transactions. Deleting it all, after two confirmations, is a panel of its own, away
 * from what's tapped more often.
 */
@Composable
internal fun YourDataSection(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val nav = navigation()
    val rootScreen = rootScreen()
    val weekly = state.weeklyBackup
    Column {
        PanelSectionTitle(stringResource(R.string.your_data))
        SettingSwitchRow(
            icon = R.drawable.ic_shield,
            name = stringResource(R.string.weekly_backup),
            description = when {
                weekly == null -> stringResource(R.string.weekly_backup_off, WeeklyBackupUseCase.Kept)
                weekly.failed -> stringResource(R.string.weekly_backup_failed, weekly.folderName)
                else -> stringResource(R.string.weekly_backup_on, weekly.folderName, WeeklyBackupUseCase.Kept)
            },
            failed = weekly?.failed == true,
            on = weekly != null,
            piece = First,
            onChange = { onEvent(SettingsEvent.SetWeeklyBackup(it, rootScreen)) },
        )
        SettingRow(
            icon = R.drawable.ic_save,
            name = stringResource(R.string.back_up_now),
            description = backUpNow(state.lastBackupAt),
            piece = PanelPiece.Middle,
            onClick = { onEvent(SettingsEvent.BackupData(rootScreen)) },
        )
        SettingRow(
            icon = R.drawable.ic_import,
            name = stringResource(R.string.import_data),
            piece = PanelPiece.Middle,
        ) {
            nav.navigateTo(ImportScreen(launchedFromOnboarding = false))
        }
        SettingRow(
            icon = R.drawable.ic_export_csv,
            name = stringResource(R.string.export_to_csv),
            description = stringResource(R.string.export_to_csv_description),
            piece = Last,
            onClick = { onEvent(SettingsEvent.ExportToCsv(rootScreen)) },
        )
        Spacer(Modifier.height(16.dp))
        SettingRow(
            icon = R.drawable.ic_delete,
            name = stringResource(R.string.delete_all_data),
            piece = PanelPiece.Alone,
            onClick = onDeleteAllData,
        )
    }
}

// When the last backup was saved, by its day: whether it's a while ago is what matters. With none known
// of, what a backup is, not that there's none: one could be made before Nivy kept its date.
@Composable
@ReadOnlyComposable
private fun backUpNow(lastBackupAt: Instant?): String {
    if (lastBackupAt == null) return stringResource(R.string.back_up_now_description)
    val day = with(LocalTimeFormatter.current) {
        lastBackupAt.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false))
    }
    return stringResource(R.string.last_backup_on, day)
}

// A feature's row: its switch, and what it does under its name.
@Composable
private fun FeatureRow(
    feature: SettingFeature,
    piece: PanelPiece,
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
) {
    SettingSwitchRow(
        icon = feature.icon,
        name = stringResource(feature.title),
        description = stringResource(feature.description),
        on = feature in state.featuresOn,
        piece = piece,
        onChange = { onEvent(SettingsEvent.SetFeature(feature, it)) },
    )
}

// Under Appearance, after the rows that open a dialog.
private val AppearanceFeatures = listOf(
    SettingFeature.CompactAccounts,
    SettingFeature.CompactCategories,
    SettingFeature.CompactTransactions,
    SettingFeature.AccountColors,
    SettingFeature.TotalAboveAccounts,
    SettingFeature.LeftADayOnHome,
    SettingFeature.CategorySearch,
)

@get:DrawableRes
private val Theme.icon: Int
    get() = when (this) {
        Theme.LIGHT -> R.drawable.home_more_menu_light_mode
        Theme.DARK -> R.drawable.home_more_menu_dark_mode
        Theme.AUTO -> R.drawable.home_more_menu_auto_mode
    }

@get:StringRes
private val PaymentsFromNotifications.label: Int
    get() = when (this) {
        PaymentsFromNotifications.Off -> R.string.payments_setting_off
        PaymentsFromNotifications.On -> R.string.payments_setting_on
        PaymentsFromNotifications.Stopped -> R.string.payments_setting_stopped
    }

@get:DrawableRes
private val SettingFeature.icon: Int
    get() = when (this) {
        SettingFeature.CompactAccounts -> R.drawable.ic_accounts
        SettingFeature.CompactCategories -> R.drawable.home_more_menu_categories
        SettingFeature.CompactTransactions -> R.drawable.ic_text_lines
        SettingFeature.AccountColors -> R.drawable.ic_paint_roller
        SettingFeature.TotalAboveAccounts -> R.drawable.ic_coins
        SettingFeature.LeftADayOnHome -> R.drawable.ic_home
        SettingFeature.CategorySearch -> R.drawable.ic_search_list
        SettingFeature.PhoneKeypad -> R.drawable.ic_phone
        SettingFeature.TitleSuggestions -> R.drawable.ic_magic_wand
    }

@get:StringRes
private val SettingFeature.title: Int
    get() = when (this) {
        SettingFeature.CompactAccounts -> R.string.compact_accounts
        SettingFeature.CompactCategories -> R.string.compact_categories
        SettingFeature.CompactTransactions -> R.string.compact_transactions
        SettingFeature.AccountColors -> R.string.account_colors_on_transactions
        SettingFeature.TotalAboveAccounts -> R.string.total_above_accounts
        SettingFeature.LeftADayOnHome -> R.string.left_a_day_on_home
        SettingFeature.CategorySearch -> R.string.search_on_categories
        SettingFeature.PhoneKeypad -> R.string.phone_keypad
        SettingFeature.TitleSuggestions -> R.string.title_suggestions
    }

@get:StringRes
private val SettingFeature.description: Int
    get() = when (this) {
        SettingFeature.CompactAccounts -> R.string.compact_accounts_description
        SettingFeature.CompactCategories -> R.string.compact_categories_description
        SettingFeature.CompactTransactions -> R.string.compact_transactions_description
        SettingFeature.AccountColors -> R.string.account_colors_on_transactions_description
        SettingFeature.TotalAboveAccounts -> R.string.total_above_accounts_description
        SettingFeature.LeftADayOnHome -> R.string.left_a_day_on_home_description
        SettingFeature.CategorySearch -> R.string.search_on_categories_description
        SettingFeature.PhoneKeypad -> R.string.phone_keypad_description
        SettingFeature.TitleSuggestions -> R.string.title_suggestions_description
    }

// A panel's first and last rows; a row alone, or between them, is PanelPiece's own.
private val First = PanelPiece(first = true, last = false)
private val Last = PanelPiece(first = false, last = true)
