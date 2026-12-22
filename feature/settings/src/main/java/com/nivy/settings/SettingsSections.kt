package com.nivy.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.data.insights.InsightsSettings
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.navigation.ExchangeRatesScreen
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.domain.logic.notification.TransactionReminderScheduler
import com.nivy.wallet.ui.component.transaction.PanelPiece
import kotlinx.collections.immutable.ImmutableSet

// Settings' sections, top to bottom, each a title and a panel of rows. A row's icon is drawn at
// its own size, so it looks as big as the others' (SettingsRowIcon).

/** The base currency and its rates, how months and dates go, and how transfers count. */
@Composable
internal fun MoneyAndDatesSection(
    currencyCode: String,
    startDateOfMonth: Int,
    dateFormat: DateDisplayFormat,
    countTransfers: Boolean,
    onChooseCurrency: () -> Unit,
    onChooseStartDay: () -> Unit,
    onChooseDateFormat: () -> Unit,
    onSetCountTransfers: (Boolean) -> Unit,
) {
    val nav = navigation()
    Column {
        SettingsSectionTitle(stringResource(R.string.money_and_dates))
        SettingRow(
            icon = R.drawable.ic_currency,
            iconSize = 46.dp,
            name = stringResource(R.string.currency),
            value = currencyCode,
            piece = First,
            onClick = onChooseCurrency,
        )
        SettingRow(
            icon = R.drawable.ic_vue_money_transfer,
            iconSize = 24.dp,
            name = stringResource(R.string.exchange_rates),
            piece = PanelPiece.Middle,
        ) {
            nav.navigateTo(ExchangeRatesScreen)
        }
        SettingRow(
            icon = R.drawable.ic_custom_calendar_m,
            iconSize = 41.dp,
            name = stringResource(R.string.month_starts_on),
            value = stringResource(R.string.day_of_month, startDateOfMonth.toString()),
            piece = PanelPiece.Middle,
            onClick = onChooseStartDay,
        )
        SettingRow(
            icon = R.drawable.ic_vue_main_calendar,
            iconSize = 26.dp,
            name = stringResource(R.string.date_format),
            value = dateFormat.example(),
            piece = PanelPiece.Middle,
            onClick = onChooseDateFormat,
        )
        SettingSwitchRow(
            icon = R.drawable.ic_custom_transfer_m,
            iconSize = 48.dp,
            name = stringResource(R.string.count_transfers),
            description = stringResource(R.string.count_transfers_description),
            on = countTransfers,
            piece = Last,
            onChange = onSetCountTransfers,
        )
    }
}

/** How the app looks: its theme, colors and shapes, and how much its lists show. */
@Composable
internal fun AppearanceSection(
    theme: Theme,
    featuresOn: ImmutableSet<SettingFeature>,
    onChooseTheme: () -> Unit,
    onChooseColors: () -> Unit,
    onChooseColorStrength: () -> Unit,
    onChooseCornerRadius: () -> Unit,
    onChooseBottomBar: () -> Unit,
    onSetFeature: (SettingFeature, Boolean) -> Unit,
) {
    Column {
        SettingsSectionTitle(stringResource(R.string.appearance))
        SettingRow(
            icon = theme.icon,
            // The sun's rays reach their box's edges; the moon leaves more of it empty.
            iconSize = when (theme) {
                Theme.LIGHT, Theme.AUTO -> 27.dp
                Theme.DARK, Theme.AMOLED_DARK -> 31.dp
            },
            name = stringResource(R.string.theme),
            value = theme.label(),
            piece = First,
            onClick = onChooseTheme,
        )
        SettingRow(
            icon = R.drawable.ic_custom_palette_m,
            // Drawn on a 48 dp grid, with its margins.
            iconSize = 42.dp,
            name = stringResource(R.string.colors),
            value = if (ColorMode.minimal) stringResource(R.string.colors_minimal) else ColorMode.palette.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseColors,
        )
        SettingRow(
            icon = R.drawable.ic_vue_weather_drop,
            iconSize = 30.dp,
            name = stringResource(R.string.color_strength),
            description = stringResource(R.string.color_strength_description),
            value = ColorMode.strength.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseColorStrength,
        )
        SettingRow(
            icon = R.drawable.ic_vue_design_bezier,
            iconSize = 26.dp,
            name = stringResource(R.string.corner_radius),
            value = cornerRadiusValue(AppCornerRadius.setting),
            piece = PanelPiece.Middle,
            onClick = onChooseCornerRadius,
        )
        SettingRow(
            icon = R.drawable.ic_vue_media_screenmirroring,
            iconSize = 24.dp,
            name = stringResource(R.string.bottom_bar),
            value = AppBottomBar.style.label(),
            piece = PanelPiece.Middle,
            onClick = onChooseBottomBar,
        )
        for (feature in AppearanceFeatures) {
            FeatureRow(
                feature = feature,
                on = feature in featuresOn,
                piece = if (feature == AppearanceFeatures.last()) Last else PanelPiece.Middle,
                onSetFeature = onSetFeature,
            )
        }
    }
}

/** How the amount's keypad is laid out, and whether a title can be picked from those used before. */
@Composable
internal fun AddingTransactionsSection(
    featuresOn: ImmutableSet<SettingFeature>,
    onSetFeature: (SettingFeature, Boolean) -> Unit,
) {
    Column {
        SettingsSectionTitle(stringResource(R.string.adding_transactions))
        FeatureRow(
            feature = SettingFeature.PhoneKeypad,
            on = SettingFeature.PhoneKeypad in featuresOn,
            piece = First,
            onSetFeature = onSetFeature,
        )
        FeatureRow(
            feature = SettingFeature.TitleSuggestions,
            on = SettingFeature.TitleSuggestions in featuresOn,
            piece = Last,
            onSetFeature = onSetFeature,
        )
    }
}

/**
 * The lock and what's hidden on Home. "Lock after leaving" is there while Lock app is on: once the
 * settings are [loaded], switching Lock app opens and closes it in place, the rows under it
 * following; before, as they're read, it's drawn at once.
 */
@Composable
internal fun PrivacySection(
    lockApp: Boolean,
    loaded: Boolean,
    lockDelay: AppLockDelay,
    hideCurrentBalance: Boolean,
    hideIncome: Boolean,
    onSetLockApp: (Boolean) -> Unit,
    onChooseLockDelay: () -> Unit,
    onSetHideCurrentBalance: (Boolean) -> Unit,
    onSetHideIncome: (Boolean) -> Unit,
) {
    Column {
        SettingsSectionTitle(stringResource(R.string.privacy))
        SettingSwitchRow(
            icon = R.drawable.ic_custom_fingerprint_m,
            // Narrow: drawn bigger, it looks as big.
            iconSize = 54.dp,
            name = stringResource(R.string.lock_app),
            description = stringResource(R.string.lock_app_description),
            on = lockApp,
            piece = First,
            onChange = onSetLockApp,
        )
        key(if (loaded) null else lockApp) {
            AnimatedVisibility(visible = lockApp, enter = openInPlace(), exit = closeInPlace()) {
                SettingRow(
                    icon = R.drawable.ic_vue_main_timer,
                    iconSize = 28.dp,
                    name = stringResource(R.string.lock_after_leaving),
                    value = lockDelay.label(),
                    piece = PanelPiece.Middle,
                    onClick = onChooseLockDelay,
                )
            }
        }
        SettingSwitchRow(
            icon = R.drawable.ic_hide_m,
            iconSize = 48.dp,
            name = stringResource(R.string.hide_balance),
            description = stringResource(R.string.hide_balance_description),
            on = hideCurrentBalance,
            piece = PanelPiece.Middle,
            onChange = onSetHideCurrentBalance,
        )
        SettingSwitchRow(
            icon = R.drawable.ic_hide_m,
            iconSize = 48.dp,
            name = stringResource(R.string.hide_income),
            description = stringResource(R.string.hide_income_description),
            on = hideIncome,
            piece = Last,
            onChange = onSetHideIncome,
        )
    }
}

/**
 * Insights' OpenRouter key, said only to be there or not, never shown, and the model it asks, by
 * its short name. Each opens its sheet.
 */
@Composable
internal fun InsightsSection(
    keyAdded: Boolean,
    model: String,
    onChooseKey: () -> Unit,
    onChooseModel: () -> Unit,
) {
    Column {
        SettingsSectionTitle(stringResource(R.string.insights))
        SettingRow(
            icon = R.drawable.ic_vue_security_key,
            iconSize = 28.dp,
            name = stringResource(R.string.insights_openrouter_key),
            description = stringResource(R.string.insights_key_description),
            value = stringResource(if (keyAdded) R.string.insights_key_added else R.string.insights_key_not_added),
            piece = First,
            onClick = onChooseKey,
        )
        SettingRow(
            icon = R.drawable.home_more_menu_reports,
            iconSize = 28.dp,
            name = stringResource(R.string.insights_model),
            value = InsightsSettings.shortName(model),
            piece = Last,
            onClick = onChooseModel,
        )
    }
}

/** The daily reminder, and when it comes, in the phone's 12 or 24 hours. */
@Composable
internal fun NotificationsSection(
    showNotifications: Boolean,
    onSetShowNotifications: (Boolean) -> Unit,
) {
    val time = with(LocalTimeFormatter.current) { TransactionReminderScheduler.ReminderTime.format() }
    Column {
        SettingsSectionTitle(stringResource(R.string.notifications))
        SettingSwitchRow(
            icon = R.drawable.ic_vue_main_notification,
            iconSize = 30.dp,
            name = stringResource(R.string.daily_reminder),
            description = stringResource(R.string.daily_reminder_description, time),
            on = showNotifications,
            piece = PanelPiece.Alone,
            onChange = onSetShowNotifications,
        )
    }
}

/**
 * What leaves the app and what comes in: a CSV of the transactions, a backup, an import, and
 * deleting it all, after two confirmations.
 */
@Composable
internal fun YourDataSection(
    onExportToCsv: () -> Unit,
    onBackupData: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val nav = navigation()
    Column {
        SettingsSectionTitle(stringResource(R.string.your_data))
        SettingRow(
            icon = R.drawable.ic_vue_pc_printer,
            iconSize = 27.dp,
            name = stringResource(R.string.export_to_csv),
            description = stringResource(R.string.export_to_csv_description),
            piece = First,
            onClick = onExportToCsv,
        )
        SettingRow(
            icon = R.drawable.ic_vue_security_shield,
            iconSize = 28.dp,
            name = stringResource(R.string.backup_data),
            piece = PanelPiece.Middle,
            onClick = onBackupData,
        )
        SettingRow(
            icon = R.drawable.ic_export_csv,
            iconSize = 41.dp,
            name = stringResource(R.string.import_data),
            piece = PanelPiece.Middle,
        ) {
            nav.navigateTo(ImportScreen(launchedFromOnboarding = false))
        }
        SettingRow(
            icon = R.drawable.ic_delete,
            iconSize = 48.dp,
            name = stringResource(R.string.delete_all_data),
            piece = Last,
            onClick = onDeleteAllData,
        )
    }
}

// A feature's row: its switch, and what it does under its name.
@Composable
private fun FeatureRow(
    feature: SettingFeature,
    on: Boolean,
    piece: PanelPiece,
    onSetFeature: (SettingFeature, Boolean) -> Unit,
) {
    SettingSwitchRow(
        icon = feature.icon,
        iconSize = feature.iconSize,
        name = stringResource(feature.title),
        description = stringResource(feature.description),
        on = on,
        piece = piece,
        onChange = { onSetFeature(feature, it) },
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
        Theme.AMOLED_DARK -> R.drawable.home_more_menu_amoled_dark_mode
        Theme.AUTO -> R.drawable.home_more_menu_auto_mode
    }

@get:DrawableRes
private val SettingFeature.icon: Int
    get() = when (this) {
        SettingFeature.CompactAccounts -> R.drawable.ic_accounts
        SettingFeature.CompactCategories -> R.drawable.home_more_menu_categories
        SettingFeature.CompactTransactions -> R.drawable.ic_vue_type_textalign_justifycenter
        SettingFeature.AccountColors -> R.drawable.ic_vue_design_roller
        SettingFeature.TotalAboveAccounts -> R.drawable.ic_vue_money_coins
        SettingFeature.LeftADayOnHome -> R.drawable.ic_home
        SettingFeature.CategorySearch -> R.drawable.ic_search
        SettingFeature.PhoneKeypad -> R.drawable.ic_vue_pc_phone
        SettingFeature.TitleSuggestions -> R.drawable.ic_vue_design_magicpen
    }

// The tabs' wallet and house and the search glass are small in their boxes, so they're drawn biggest.
private val SettingFeature.iconSize: Dp
    get() = when (this) {
        SettingFeature.CompactAccounts -> 45.dp
        SettingFeature.CompactCategories -> 24.dp
        SettingFeature.CompactTransactions -> 28.dp
        SettingFeature.AccountColors -> 30.dp
        SettingFeature.TotalAboveAccounts -> 30.dp
        SettingFeature.LeftADayOnHome -> 44.dp
        SettingFeature.CategorySearch -> 48.dp
        SettingFeature.PhoneKeypad -> 31.dp
        SettingFeature.TitleSuggestions -> 28.dp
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
