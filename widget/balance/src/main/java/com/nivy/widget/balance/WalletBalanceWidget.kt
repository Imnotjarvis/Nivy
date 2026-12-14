package com.nivy.widget.balance

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import com.nivy.base.DefaultCornerRadiusDp
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.domain.AppStarter
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount

object PrefsKey {
    const val APP_LOCKED = "appLocked"
    const val BALANCE = "balance_v2"
    const val CURRENCY = "currency"
    const val INCOME = "income_v2"
    const val EXPENSE = "expense_v2"
    const val CORNER_RADIUS = "cornerRadius"
    const val PERIOD = "period"
    const val HIDE_BALANCE = "hideBalance"
    const val HIDE_INCOME = "hideIncome"
    const val THEME = "theme"
    const val PALETTE = "palette"
    const val MINIMAL_COLORS = "minimalColors"
}

/**
 * How the widget writes its three figures, the balance, the income and the expenses: as Home
 * writes them, in [currency]'s format and in full, shortened from 100k on (123.46k).
 */
internal fun widgetAmount(amount: Double, currency: String): String = formatAmount(amount, currency, shorten = true)

/** The balance's number, or Home's mask while the settings hide it; its code stays beside it either way, as on Home. */
internal fun widgetBalance(balance: Double, currency: String, hidden: Boolean): String =
    if (hidden) HiddenAmount else widgetAmount(balance, currency)

/** Income or expenses with their code, or Home's mask alone while the settings hide the income, as Home's cards do. */
internal fun widgetFigure(amount: Double, currency: String, hidden: Boolean = false): String =
    if (hidden) HiddenAmount else amountAndCode(amount, currency, shorten = true)

/** Keeps what the worker read for the widget to draw. */
internal fun MutablePreferences.store(shown: WalletBalanceWidgetNumbers.Shown) {
    this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] = shown.appLocked
    this[doublePreferencesKey(PrefsKey.BALANCE)] = shown.balance
    this[stringPreferencesKey(PrefsKey.CURRENCY)] = shown.currency
    this[doublePreferencesKey(PrefsKey.INCOME)] = shown.income
    this[doublePreferencesKey(PrefsKey.EXPENSE)] = shown.expense
    this[stringPreferencesKey(PrefsKey.PERIOD)] = shown.period
    this[booleanPreferencesKey(PrefsKey.HIDE_BALANCE)] = shown.hideBalance
    this[booleanPreferencesKey(PrefsKey.HIDE_INCOME)] = shown.hideIncome
    this[stringPreferencesKey(PrefsKey.THEME)] = shown.theme.name
    this[stringPreferencesKey(PrefsKey.PALETTE)] = shown.palette.name
    this[booleanPreferencesKey(PrefsKey.MINIMAL_COLORS)] = shown.minimalColors
}

/**
 * What the worker last kept. Until it has read anything: nothing hidden, no month's name, and the
 * app's own defaults, its theme following the phone.
 */
internal fun Preferences.shown() = WalletBalanceWidgetNumbers.Shown(
    appLocked = this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] ?: false,
    currency = this[stringPreferencesKey(PrefsKey.CURRENCY)] ?: "USD",
    balance = this[doublePreferencesKey(PrefsKey.BALANCE)] ?: 0.00,
    income = this[doublePreferencesKey(PrefsKey.INCOME)] ?: 0.00,
    expense = this[doublePreferencesKey(PrefsKey.EXPENSE)] ?: 0.00,
    period = this[stringPreferencesKey(PrefsKey.PERIOD)].orEmpty(),
    hideBalance = this[booleanPreferencesKey(PrefsKey.HIDE_BALANCE)] ?: false,
    hideIncome = this[booleanPreferencesKey(PrefsKey.HIDE_INCOME)] ?: false,
    theme = Theme.entries.find { it.name == this[stringPreferencesKey(PrefsKey.THEME)] } ?: Theme.AUTO,
    palette = ColorPalette.entries.find { it.name == this[stringPreferencesKey(PrefsKey.PALETTE)] }
        ?: ColorPalette.NIVY,
    minimalColors = this[booleanPreferencesKey(PrefsKey.MINIMAL_COLORS)] ?: false,
)

class WalletBalanceWidget(
    private val getAppStarter: () -> AppStarter,
) : GlanceAppWidget() {
    // One look for each of these sizes; the launcher shows the one that fits as the widget is resized.
    override val sizeMode = SizeMode.Responsive(WidgetFit.sizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val shown = prefs.shown()
            // The app's corner radius, from Android 12; until the worker has read it, its default.
            val cornerRadius = prefs[floatPreferencesKey(PrefsKey.CORNER_RADIUS)] ?: DefaultCornerRadiusDp

            WalletBalanceWidgetContent(
                appLocked = shown.appLocked,
                balance = widgetBalance(shown.balance, shown.currency, hidden = shown.hideBalance),
                currency = shown.currency,
                period = shown.period,
                income = widgetFigure(shown.income, shown.currency, hidden = shown.hideIncome),
                expense = widgetFigure(shown.expense, shown.currency),
                colors = widgetColors(shown.theme, shown.palette.colorsFor(context), shown.minimalColors),
                cornerRadius = cornerRadius.dp,
                // Activity actions, so a tap opens the app directly instead of going through a
                // broadcast receiver.
                actions = WidgetActions(
                    onIncomeClick = actionStartActivity(
                        getAppStarter().addTransactionIntent(TransactionType.INCOME)
                    ),
                    onExpenseClick = actionStartActivity(
                        getAppStarter().addTransactionIntent(TransactionType.EXPENSE)
                    ),
                    onTransferClick = actionStartActivity(
                        getAppStarter().addTransactionIntent(TransactionType.TRANSFER)
                    ),
                    onWidgetClick = actionStartActivity(getAppStarter().homeIntent()),
                ),
            )
        }
    }
}
