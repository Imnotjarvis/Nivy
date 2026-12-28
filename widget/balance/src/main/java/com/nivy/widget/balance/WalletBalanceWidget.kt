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
import androidx.glance.LocalContext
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
import com.nivy.domain.AppStarter
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.widget.look.WidgetLook
import com.nivy.widget.look.widgetNeeds

object PrefsKey {
    const val APP_LOCKED = "appLocked"
    const val BALANCE = "balance_v2"
    const val CURRENCY = "currency"
    const val INCOME = "income_v2"
    const val EXPENSE = "expense_v2"
    const val CORNER_RADIUS = "cornerRadius"
    const val PERIOD = "period"
    const val IN_MONTH = "inMonth"
    const val IN_MONTH_SHORT = "inMonthShort"
    const val LEFT_A_DAY = "leftADay"
    const val LEFT_ON_LAST_DAY = "leftOnLastDay"
    const val HIDDEN_AMOUNTS = "hiddenAmounts"
    const val HIDES_FLOW_SIGN = "hidesFlowSign"
    const val NUMBER_FORMAT = "numberFormat"
    const val THEME = "theme"
    const val PALETTE = "palette"
    const val MINIMAL_COLORS = "minimalColors"

    // What widgets kept before HIDDEN_AMOUNTS took their place: read while it's missing, never written.
    const val HIDE_AMOUNTS = "hideAmounts"
    const val HIDE_BALANCE = "hideBalance"
    const val HIDE_INCOME = "hideIncome"
}

/** Keeps what the worker read for the widget to draw. */
internal fun MutablePreferences.store(shown: WalletBalanceWidgetNumbers.Shown) {
    this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] = shown.appLocked
    this[doublePreferencesKey(PrefsKey.BALANCE)] = shown.balance
    this[stringPreferencesKey(PrefsKey.CURRENCY)] = shown.currency
    this[doublePreferencesKey(PrefsKey.INCOME)] = shown.income
    this[doublePreferencesKey(PrefsKey.EXPENSE)] = shown.expense
    this[stringPreferencesKey(PrefsKey.PERIOD)] = shown.period
    this[stringPreferencesKey(PrefsKey.IN_MONTH)] = shown.inMonth
    this[stringPreferencesKey(PrefsKey.IN_MONTH_SHORT)] = shown.inMonthShort
    store(shown.leftADay)
    this[stringSetPreferencesKey(PrefsKey.HIDDEN_AMOUNTS)] = shown.hidden.map { it.name }.toSet()
    this[booleanPreferencesKey(PrefsKey.HIDES_FLOW_SIGN)] = shown.hidesFlowSign
    this[stringPreferencesKey(PrefsKey.NUMBER_FORMAT)] = shown.numberFormat.name
    this[stringPreferencesKey(PrefsKey.THEME)] = shown.theme.name
    this[stringPreferencesKey(PrefsKey.PALETTE)] = shown.palette.name
    this[booleanPreferencesKey(PrefsKey.MINIMAL_COLORS)] = shown.minimalColors
}

// With none, as once the salary is taken away, none stays from before.
private fun MutablePreferences.store(leftADay: LeftADay?) {
    if (leftADay == null) {
        remove(doublePreferencesKey(PrefsKey.LEFT_A_DAY))
        remove(booleanPreferencesKey(PrefsKey.LEFT_ON_LAST_DAY))
    } else {
        this[doublePreferencesKey(PrefsKey.LEFT_A_DAY)] = leftADay.amount
        this[booleanPreferencesKey(PrefsKey.LEFT_ON_LAST_DAY)] = leftADay.lastDay
    }
}

/**
 * What the worker last kept. Until it has read anything: nothing hidden, no month's name, nothing left a
 * day, and the app's own defaults, its theme and its number format following the phone.
 */
internal fun Preferences.shown() = WalletBalanceWidgetNumbers.Shown(
    appLocked = this[booleanPreferencesKey(PrefsKey.APP_LOCKED)] ?: false,
    currency = this[stringPreferencesKey(PrefsKey.CURRENCY)] ?: "USD",
    balance = this[doublePreferencesKey(PrefsKey.BALANCE)] ?: 0.00,
    income = this[doublePreferencesKey(PrefsKey.INCOME)] ?: 0.00,
    expense = this[doublePreferencesKey(PrefsKey.EXPENSE)] ?: 0.00,
    period = this[stringPreferencesKey(PrefsKey.PERIOD)].orEmpty(),
    inMonth = this[stringPreferencesKey(PrefsKey.IN_MONTH)].orEmpty(),
    inMonthShort = this[stringPreferencesKey(PrefsKey.IN_MONTH_SHORT)].orEmpty(),
    leftADay = this[doublePreferencesKey(PrefsKey.LEFT_A_DAY)]?.let { amount ->
        LeftADay(amount, lastDay = this[booleanPreferencesKey(PrefsKey.LEFT_ON_LAST_DAY)] ?: false)
    },
    hidden = hiddenAmounts(),
    hidesFlowSign = hidesFlowSign(),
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

// Kept before the cash flow showed, a widget goes by the groups it hides.
private fun Preferences.hidesFlowSign(): Boolean = this[booleanPreferencesKey(PrefsKey.HIDES_FLOW_SIGN)]
    ?: hiddenAmounts().let { it != AmountGroup.All && (AmountGroup.INCOME in it || AmountGroup.SPENDING in it) }

// Like the phone, as before there was a choice, for a widget kept before the app was updated.
private fun Preferences.writesNumbersIn(): NumberDisplayFormat {
    val kept = this[stringPreferencesKey(PrefsKey.NUMBER_FORMAT)]
    return NumberDisplayFormat.entries.find { it.name == kept } ?: NumberDisplayFormat.Default
}

class WalletBalanceWidget(
    private val getAppStarter: (Context) -> AppStarter = { it.widgetNeeds().appStarter() },
) : GlanceAppWidget() {
    // Drawn for the very size it has, and again as that changes: how large its text is comes from its room.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Kept() }
    }

    /** The widget as the worker last kept it. */
    @Composable
    internal fun Kept() {
        val context = LocalContext.current
        val appStarter = getAppStarter(context)
        val prefs = currentState<Preferences>()
        val shown = prefs.shown()
        // The app's corner radius, from Android 12; until the worker has read it, its default.
        val cornerRadius = prefs[floatPreferencesKey(PrefsKey.CORNER_RADIUS)] ?: DefaultCornerRadiusDp

        WalletBalanceWidgetContent(
            words = shown.words(context.resources),
            look = WidgetLook(shown.theme, shown.palette, shown.minimalColors, cornerRadius.dp),
            // Activity actions, so a tap opens the app directly instead of going through a
            // broadcast receiver.
            actions = WidgetActions(
                onAdd = { add -> actionStartActivity(appStarter.addTransactionIntent(add.type)) },
                onWidgetClick = actionStartActivity(appStarter.homeIntent()),
            ),
        )
    }
}
