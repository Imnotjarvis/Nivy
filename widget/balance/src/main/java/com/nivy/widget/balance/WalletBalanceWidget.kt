package com.nivy.widget.balance

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import com.nivy.base.DefaultCornerRadiusDp
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.colors
import com.nivy.domain.AppStarter
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.masked
import com.nivy.wallet.utils.shortenAlways
import com.nivy.wallet.utils.shouldShortAmount

object PrefsKey {
    const val APP_LOCKED = "appLocked"
    const val BALANCE = "balance_v2"
    const val CURRENCY = "currency"
    const val INCOME = "income_v2"
    const val EXPENSE = "expense_v2"
    const val CORNER_RADIUS = "cornerRadius"
    const val PERIOD = "period"
    const val HIDDEN_AMOUNTS = "hiddenAmounts"
    const val NUMBER_FORMAT = "numberFormat"
    const val THEME = "theme"
    const val PALETTE = "palette"
    const val MINIMAL_COLORS = "minimalColors"

    // What widgets kept before HIDDEN_AMOUNTS took their place: read while it's missing, never written.
    const val HIDE_AMOUNTS = "hideAmounts"
    const val HIDE_BALANCE = "hideBalance"
    const val HIDE_INCOME = "hideIncome"
}

/**
 * How the widget writes its three figures, the balance, the income and the expenses: as Home
 * writes them, in [currency]'s format and in full, shortened from 100k on (123.46k), or masked
 * while the settings hide its group of amounts. It goes by [hidden] and [format], which the worker
 * read from the settings, not by what the app's screens go by (AmountPrivacy,
 * AppNumberFormat.chosen): those aren't set in a process started for the widget alone. The balance's
 * code is drawn beside its number, hidden or not.
 */
internal fun widgetAmount(
    amount: Double,
    currency: String,
    hidden: Boolean,
    format: NumberDisplayFormat,
): String = when {
    hidden -> amount.masked(NivyCurrency.fromCode(currency))
    shouldShortAmount(amount) -> shortenAlways(amount, format)
    else -> amount.formatAlways(currency, format)
}

/** Income or expenses as [widgetAmount] writes them, with their code, hidden or not, as on Home's tiles. */
internal fun widgetFigure(
    amount: Double,
    currency: String,
    hidden: Boolean,
    format: NumberDisplayFormat,
): String = "${widgetAmount(amount, currency, hidden, format)} $currency"

/** Keeps what the worker read for the widget to draw. */
internal fun MutablePreferences.store(shown: WalletBalanceWidgetNumbers.Shown) {
    this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] = shown.appLocked
    this[doublePreferencesKey(PrefsKey.BALANCE)] = shown.balance
    this[stringPreferencesKey(PrefsKey.CURRENCY)] = shown.currency
    this[doublePreferencesKey(PrefsKey.INCOME)] = shown.income
    this[doublePreferencesKey(PrefsKey.EXPENSE)] = shown.expense
    this[stringPreferencesKey(PrefsKey.PERIOD)] = shown.period
    this[stringSetPreferencesKey(PrefsKey.HIDDEN_AMOUNTS)] = shown.hidden.map { it.name }.toSet()
    this[stringPreferencesKey(PrefsKey.NUMBER_FORMAT)] = shown.numberFormat.name
    this[stringPreferencesKey(PrefsKey.THEME)] = shown.theme.name
    this[stringPreferencesKey(PrefsKey.PALETTE)] = shown.palette.name
    this[booleanPreferencesKey(PrefsKey.MINIMAL_COLORS)] = shown.minimalColors
}

/**
 * What the worker last kept. Until it has read anything: nothing hidden, no month's name, and the
 * app's own defaults, its theme and its number format following the phone.
 */
internal fun Preferences.shown() = WalletBalanceWidgetNumbers.Shown(
    appLocked = this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] ?: false,
    currency = this[stringPreferencesKey(PrefsKey.CURRENCY)] ?: "USD",
    balance = this[doublePreferencesKey(PrefsKey.BALANCE)] ?: 0.00,
    income = this[doublePreferencesKey(PrefsKey.INCOME)] ?: 0.00,
    expense = this[doublePreferencesKey(PrefsKey.EXPENSE)] ?: 0.00,
    period = this[stringPreferencesKey(PrefsKey.PERIOD)].orEmpty(),
    hidden = hiddenAmounts(),
    numberFormat = writesNumbersIn(),
    theme = Theme.stored(this[stringPreferencesKey(PrefsKey.THEME)]) ?: Theme.AUTO,
    palette = ColorPalette.stored(this[stringPreferencesKey(PrefsKey.PALETTE)]) ?: ColorPalette.NIVY,
    minimalColors = this[booleanPreferencesKey(PrefsKey.MINIMAL_COLORS)] ?: false,
)

// A widget is drawn from what it kept before the worker reads the settings again. Kept before the
// app was updated, that's Hide amounts, when it hid them all, or before it Hide balance and Hide
// income: either one hides every amount, as in the app.
private fun Preferences.hiddenAmounts(): Set<AmountGroup> {
    val kept = this[stringSetPreferencesKey(PrefsKey.HIDDEN_AMOUNTS)]
    if (kept != null) return AmountGroup.stored(kept).orEmpty()
    val hidesAll = this[booleanPreferencesKey(PrefsKey.HIDE_AMOUNTS)]
        ?: listOf(PrefsKey.HIDE_BALANCE, PrefsKey.HIDE_INCOME).any { this[booleanPreferencesKey(it)] == true }
    return if (hidesAll) AmountGroup.All else emptySet()
}

// Like the phone, as before there was a choice, for a widget kept before the app was updated.
private fun Preferences.writesNumbersIn(): NumberDisplayFormat {
    val kept = this[stringPreferencesKey(PrefsKey.NUMBER_FORMAT)]
    return NumberDisplayFormat.entries.find { it.name == kept } ?: NumberDisplayFormat.Default
}

class WalletBalanceWidget(
    private val getAppStarter: () -> AppStarter,
) : GlanceAppWidget() {
    // One look for each of these sizes; the launcher shows the one that fits as the widget is resized.
    override val sizeMode = SizeMode.Responsive(WidgetFit.sizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Kept() }
    }

    /** The widget as the worker last kept it. */
    @Composable
    internal fun Kept() {
        val prefs = currentState<Preferences>()
        val shown = prefs.shown()
        val hidden = shown.hidden
        // The app's corner radius, from Android 12; until the worker has read it, its default.
        val cornerRadius = prefs[floatPreferencesKey(PrefsKey.CORNER_RADIUS)] ?: DefaultCornerRadiusDp

        WalletBalanceWidgetContent(
            appLocked = shown.appLocked,
            balance = widgetAmount(shown.balance, shown.currency, AmountGroup.BALANCES in hidden, shown.numberFormat),
            currency = shown.currency,
            period = shown.period,
            income = widgetFigure(shown.income, shown.currency, AmountGroup.INCOME in hidden, shown.numberFormat),
            expense = widgetFigure(shown.expense, shown.currency, AmountGroup.SPENDING in hidden, shown.numberFormat),
            colors = widgetColors(shown.theme, shown.palette.colors(), shown.minimalColors)
                .copy(wallpaper = shown.palette.wallpaperAccent(shown.theme, shown.minimalColors)),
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
