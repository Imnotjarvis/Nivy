package com.nivy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The app's settings and small bits of UI state, kept in DataStore.
 *
 * The key names are the ones the app used in its old SharedPreferences file ("ivy_wallet_prefs"):
 * the DataStore copies that file over on first use (see Datastore.kt), so users keep their
 * settings, and backups keep their format.
 */
@Singleton
class AppPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun isOnboardingCompleted(): Boolean = get(OnboardingCompleted, false)
    suspend fun setOnboardingCompleted(completed: Boolean) = set(OnboardingCompleted, completed)

    suspend fun lastSelectedAccountId(): String? = dataStore.data.first()[LastSelectedAccountId]

    /** Nobody asks for it to be kept: on a phone with no room for it, the one before stays. */
    suspend fun setLastSelectedAccountId(id: String) {
        try {
            set(LastSelectedAccountId, id)
        } catch (e: IOException) {
            Timber.e(e, "The account last chosen wasn't kept")
        }
    }

    suspend fun isAppLockEnabled(): Boolean = get(AppLockEnabled, false)
    suspend fun setAppLockEnabled(enabled: Boolean) = set(AppLockEnabled, enabled)

    /** The lock setting as it changes, for the activity that enforces it. */
    val appLockEnabled: Flow<Boolean> =
        dataStore.data.map { it[AppLockEnabled] ?: false }.distinctUntilChanged()

    /** How long the app can be away before it locks, as it changes. */
    val appLockDelay: Flow<AppLockDelay> = dataStore.data.map { prefs ->
        AppLockDelay.entries.find { it.name == prefs[LockDelay] } ?: AppLockDelay.Default
    }.distinctUntilChanged()
    suspend fun setAppLockDelay(delay: AppLockDelay) = set(LockDelay, delay.name)

    /** The day of the month the user's months start on, as it changes. */
    val monthStartDay: Flow<Int> = dataStore.data.map { it[StartDayOfMonth] ?: 1 }.distinctUntilChanged()
    suspend fun startDayOfMonth(): Int = monthStartDay.first()
    suspend fun setStartDayOfMonth(day: Int) = set(StartDayOfMonth, day)

    /** How dates are shown, as it changes. */
    val dateFormat: Flow<DateDisplayFormat> = dataStore.data.map { prefs ->
        DateDisplayFormat.entries.find { it.name == prefs[DateFormat] } ?: DateDisplayFormat.Default
    }.distinctUntilChanged()
    suspend fun setDateFormat(format: DateDisplayFormat) = set(DateFormat, format.name)

    /** How numbers are written, as it changes. */
    val numberFormat: Flow<NumberDisplayFormat> = dataStore.data.map { prefs ->
        NumberDisplayFormat.entries.find { it.name == prefs[NumberFormat] } ?: NumberDisplayFormat.Default
    }.distinctUntilChanged()
    suspend fun setNumberFormat(format: NumberDisplayFormat) = set(NumberFormat, format.name)

    /** The corner radius the user picked, in dp, or null to match the phone's screen corners. */
    val cornerRadius: Flow<Int?> = dataStore.data.map { it[CornerRadiusDp] }.distinctUntilChanged()
    suspend fun setCornerRadius(dp: Int?) {
        dataStore.edit { if (dp == null) it.remove(CornerRadiusDp) else it[CornerRadiusDp] = dp }
    }

    /** Whether the app is drawn in greys only (see ColorMode). */
    val minimalColors: Flow<Boolean> = dataStore.data.map { it[MinimalColors] ?: false }.distinctUntilChanged()
    suspend fun setMinimalColors(minimal: Boolean) = set(MinimalColors, minimal)

    /** The palette the accent comes from (see ColorMode), as it changes: Nivy's until another is chosen. */
    val colorPalette: Flow<ColorPalette> = dataStore.data.map { prefs ->
        ColorPalette.stored(prefs[ColorPaletteName]) ?: ColorPalette.NIVY
    }.distinctUntilChanged()
    suspend fun setColorPalette(palette: ColorPalette) = set(ColorPaletteName, palette.name)

    /** How much of their color items show (see ColorMode), as it changes: soft until another is chosen. */
    val colorStrength: Flow<ColorStrength> = dataStore.data.map { prefs ->
        ColorStrength.entries.find { it.name == prefs[ColorStrengthName] } ?: ColorStrength.SOFT
    }.distinctUntilChanged()
    suspend fun setColorStrength(strength: ColorStrength) = set(ColorStrengthName, strength.name)

    val bottomBarStyle: Flow<BottomBarStyle> = dataStore.data.map { prefs ->
        BottomBarStyle.entries.find { it.name == prefs[BottomBarStyleName] } ?: BottomBarStyle.PILL
    }.distinctUntilChanged()
    suspend fun setBottomBarStyle(style: BottomBarStyle) = set(BottomBarStyleName, style.name)

    /** Whether the daily reminder is on, as it changes: it is until it's turned off. */
    val dailyReminder: Flow<Boolean> = dataStore.data.map { it[ShowNotifications] ?: true }.distinctUntilChanged()
    suspend fun showNotifications(): Boolean = dailyReminder.first()
    suspend fun setShowNotifications(show: Boolean) = set(ShowNotifications, show)

    /**
     * Whether the app, the widget and the notifications hide amounts, those of [amountsToHide] (see
     * AmountPrivacy), as it changes. Until it's set, it's on when Hide balance or Hide income was, the
     * two settings it took the place of: what they hid stays hidden.
     */
    val hideAmounts: Flow<Boolean> = dataStore.data.map { it.hidesAmounts() }.distinctUntilChanged()
    suspend fun setHideAmounts(hide: Boolean) {
        dataStore.edit { prefs ->
            prefs[HideAmounts] = hide
            HideAmountsBefore.forEach { prefs.remove(it) }
        }
    }

    /**
     * Which amounts are hidden while [hideAmounts] is on, as it changes: all of them until some are chosen,
     * and never none, or Hide amounts would do nothing.
     */
    val amountsToHide: Flow<Set<AmountGroup>> = dataStore.data
        .map { prefs -> AmountGroup.stored(prefs[AmountsToHide]) ?: AmountGroup.All }
        .distinctUntilChanged()
    suspend fun setAmountsToHide(groups: Set<AmountGroup>) = set(AmountsToHide, groups.map { it.name }.toSet())

    /**
     * Each change of a setting the balance widget draws with: the theme, the palette, minimal
     * colors, whether amounts are hidden and which, the number format, the lock, and the start day and
     * date format that name its month. The app redraws the widget on it, and those that add a
     * transaction too, as they draw in the same theme and colors.
     */
    val balanceWidgetChanges: Flow<Unit> = dataStore.data
        .map { prefs -> BalanceWidgetSettings.map { prefs[it] } + prefs.hidesAmounts() }
        .distinctUntilChanged()
        .drop(1)
        .map { }

    /** Whether transfers count as income and expenses, as it changes. */
    val countTransfers: Flow<Boolean> =
        dataStore.data.map { it[TransfersAsIncomeExpense] ?: false }.distinctUntilChanged()
    suspend fun transfersAsIncomeExpense(): Boolean = countTransfers.first()
    suspend fun setTransfersAsIncomeExpense(enabled: Boolean) = set(TransfersAsIncomeExpense, enabled)

    suspend fun categorySortOrder(default: Int): Int = get(CategorySortOrder, default)
    suspend fun setCategorySortOrder(order: Int) = set(CategorySortOrder, order)

    /** Whether the pie chart splits its total by account, as last chosen, rather than by category. */
    suspend fun pieChartByAccount(): Boolean = get(PieChartByAccount, false)
    suspend fun setPieChartByAccount(byAccount: Boolean) = set(PieChartByAccount, byAccount)

    /** Whether an account's or a category's page shows its period's chart open, as last left: open at first. */
    suspend fun periodChartExpanded(): Boolean = get(PeriodChartExpanded, true)
    suspend fun setPeriodChartExpanded(expanded: Boolean) = set(PeriodChartExpanded, expanded)

    /** The user's settings; null until onboarding (or a backup, or the old database) sets them. */
    suspend fun settings(): AppSettings? {
        val prefs = dataStore.data.first()
        val baseCurrency = prefs[BaseCurrency] ?: return null
        return AppSettings(
            theme = Theme.stored(prefs[ThemeName]) ?: Theme.AUTO,
            baseCurrency = baseCurrency,
            bufferAmount = prefs[BufferAmount] ?: 0.0,
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        dataStore.edit {
            it[ThemeName] = settings.theme.name
            it[BaseCurrency] = settings.baseCurrency
            it[BufferAmount] = settings.bufferAmount
        }
    }

    suspend fun baseCurrency(): String? = dataStore.data.first()[BaseCurrency]

    /** The salary and what's set aside are in the base currency: they follow it to the new one at [rate]. */
    suspend fun setBaseCurrency(code: String, rate: Double = 1.0) {
        dataStore.edit { prefs ->
            prefs[BaseCurrency] = code
            listOf(Salary, BufferAmount).forEach { key -> prefs[key]?.let { prefs[key] = it * rate } }
        }
    }

    /**
     * Runs [write], which saves settings along with rows of the database. Cut short, as by a database with no
     * room for the rows, it leaves the settings as they were before it.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun allOrNone(write: suspend () -> Unit) {
        val before = dataStore.data.first()
        try {
            write()
        } catch (e: Throwable) {
            withContext(NonCancellable) { putBack(before) }
            throw e
        }
    }

    private suspend fun putBack(settings: Preferences) {
        try {
            dataStore.updateData { settings }
        } catch (e: IOException) {
            Timber.e(e, "The settings couldn't be put back")
        }
    }

    /** The theme picked, or a restored backup's, as it changes: none until one is set. */
    val theme: Flow<Theme> = dataStore.data.mapNotNull { Theme.stored(it[ThemeName]) }.distinctUntilChanged()
    suspend fun setTheme(theme: Theme) = set(ThemeName, theme.name)

    /** The salary each month's buckets split, in the base currency: 0 until it's set. */
    suspend fun salary(): Double = get(Salary, 0.0)

    /** The share of the salary that's set aside, from 0 to 1, when it's set as a share: null as an amount. */
    suspend fun setAsideShare(): Double? = dataStore.data.first()[SetAsideShare]

    /** Whether each month's salary is what comes in that month, rather than the fixed [salary]. */
    suspend fun salaryFromIncome(): Boolean = get(SalaryFromIncome, false)

    /**
     * The month the spending money carries over from, kept as "2026-06": what each month from it
     * doesn't spend goes to the next. Null while it's off, and for a month that can't be read.
     */
    suspend fun carrySince(): YearMonth? = dataStore.data.first()[CarrySince]?.let(::yearMonthOrNull)

    /**
     * Saves the buckets: the [salary], and what's set aside of it, the settings' buffer amount. Set
     * as a [share] of the salary, the share is kept too, to show it and to follow the salary. With
     * [fromIncome], each month's salary is what comes in that month; the fixed one stays for when
     * it's set again. From [carrySince], what a month doesn't spend carries over; none, it's off.
     */
    suspend fun setBuckets(
        salary: Double,
        setAside: Double,
        share: Double?,
        fromIncome: Boolean = false,
        carrySince: YearMonth? = null,
    ) {
        dataStore.edit {
            it[Salary] = salary
            it[BufferAmount] = setAside
            if (share != null) it[SetAsideShare] = share else it.remove(SetAsideShare)
            it[SalaryFromIncome] = fromIncome
            if (carrySince != null) it[CarrySince] = carrySince.toString() else it.remove(CarrySince)
        }
    }

    // Home screen cards the user dismissed, by card id.
    suspend fun isCardDismissed(cardId: String): Boolean = get(cardDismissedKey(cardId), false)
    suspend fun setCardDismissed(cardId: String) = set(cardDismissedKey(cardId), true)

    /** When the exchange rates were last downloaded for [baseCurrency], or null if they never were. */
    suspend fun exchangeRatesSyncedAt(baseCurrency: String): Instant? {
        val prefs = dataStore.data.first()
        if (prefs[ExchangeRatesSyncedFor] != baseCurrency) return null
        return prefs[ExchangeRatesSyncedAt]?.let(Instant::ofEpochMilli)
    }

    suspend fun setExchangeRatesSynced(baseCurrency: String, at: Instant) {
        dataStore.edit {
            it[ExchangeRatesSyncedFor] = baseCurrency
            it[ExchangeRatesSyncedAt] = at.toEpochMilli()
        }
    }

    /** The months of Italy's consumer price index downloaded so far (see ConsumerPricesRepository). */
    suspend fun consumerPrices(): Map<YearMonth, Double> =
        dataStore.data.first()[ConsumerPriceIndex].orEmpty().split(',').filter { it.isNotEmpty() }.associate { entry ->
            val (month, index) = entry.split('=')
            YearMonth.parse(month) to index.toDouble()
        }

    suspend fun setConsumerPrices(index: Map<YearMonth, Double>) =
        set(ConsumerPriceIndex, index.entries.joinToString(",") { (month, value) -> "$month=$value" })

    /** When a download of the consumer price index was last tried, or null if none was. */
    suspend fun consumerPricesTriedAt(): Instant? =
        dataStore.data.first()[ConsumerPricesTriedAt]?.let(Instant::ofEpochMilli)
    suspend fun setConsumerPricesTried(at: Instant) = set(ConsumerPricesTriedAt, at.toEpochMilli())

    /**
     * The due transactions of automatic planned payments that were added and then taken back: they
     * stay due, to be paid or skipped by hand, rather than be added again.
     */
    suspend fun declinedAutomaticPayments(): Set<String> = get(DeclinedAutomaticPayments, emptySet())
    suspend fun setDeclinedAutomaticPayments(ids: Set<String>) = set(DeclinedAutomaticPayments, ids)

    /** Whether the payments the chosen apps' notifications tell of are added, as it changes: off until turned on. */
    val paymentsFromNotifications: Flow<Boolean> =
        dataStore.data.map { it[PaymentsFromNotifications] ?: false }.distinctUntilChanged()
    suspend fun setPaymentsFromNotifications(on: Boolean) = set(PaymentsFromNotifications, on)

    /** Whether Nivy says so, with a notification of its own, when it adds a payment from another app's. */
    suspend fun tellPayments(): Boolean = get(TellPayments, true)
    suspend fun setTellPayments(tell: Boolean) = set(TellPayments, tell)

    /** When a chosen app last posted a notification that Nivy got, or null if none did. */
    suspend fun paymentsHeardAt(): Instant? = dataStore.data.first()[PaymentsHeardAt]?.let(Instant::ofEpochMilli)
    suspend fun setPaymentsHeardAt(at: Instant) = set(PaymentsHeardAt, at.toEpochMilli())

    private suspend fun <T> get(key: Preferences.Key<T>, default: T): T =
        dataStore.data.first()[key] ?: default

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        dataStore.edit { it[key] = value }
    }

    companion object {
        /** The SharedPreferences file these settings used to live in. */
        const val LegacySharedPreferencesName = "ivy_wallet_prefs"

        private val OnboardingCompleted = booleanPreferencesKey("onboarding_completed")
        private val LastSelectedAccountId = stringPreferencesKey("last_selected_account_id")
        private val AppLockEnabled = booleanPreferencesKey("lock_app")
        private val LockDelay = stringPreferencesKey("lock_delay")
        private val StartDayOfMonth = intPreferencesKey("start_date_of_month")
        private val DateFormat = stringPreferencesKey("date_format")
        private val NumberFormat = stringPreferencesKey("number_format")
        private val CornerRadiusDp = intPreferencesKey("corner_radius")
        private val MinimalColors = booleanPreferencesKey("minimal_colors")
        private val ColorPaletteName = stringPreferencesKey("color_palette")
        private val ColorStrengthName = stringPreferencesKey("color_strength")
        private val BottomBarStyleName = stringPreferencesKey("bottom_bar_style")
        private val ShowNotifications = booleanPreferencesKey("show_notifications")
        private val HideAmounts = booleanPreferencesKey("hide_amounts")
        private val AmountsToHide = stringSetPreferencesKey("amounts_to_hide")

        // Hide balance and Hide income, as phones that had them keep them until Hide amounts is set.
        private val HideAmountsBefore = HideAmountsNamesBefore.map(::booleanPreferencesKey)
        private val TransfersAsIncomeExpense = booleanPreferencesKey("transfers_as_inc_exp")
        private val CategorySortOrder = intPreferencesKey("categorySortOrder")
        private val PieChartByAccount = booleanPreferencesKey("pie_chart_by_account")
        private val PeriodChartExpanded = booleanPreferencesKey("period_chart_expanded")
        private val ExchangeRatesSyncedFor = stringPreferencesKey("exchange_rates_synced_for")
        private val ExchangeRatesSyncedAt = longPreferencesKey("exchange_rates_synced_at")
        private val ConsumerPriceIndex = stringPreferencesKey("consumer_price_index")
        private val ConsumerPricesTriedAt = longPreferencesKey("consumer_prices_tried_at")
        private val DeclinedAutomaticPayments = stringSetPreferencesKey("declined_automatic_payments")
        private val PaymentsFromNotifications = booleanPreferencesKey("payments_from_notifications")
        private val TellPayments = booleanPreferencesKey("tell_payments")
        private val PaymentsHeardAt = longPreferencesKey("payments_heard_at")
        private const val CardDismissedSuffix = "_cj_dismissed"

        // The settings that used to live in the database's settings table.
        internal val ThemeName = stringPreferencesKey("settings_theme")
        internal val BaseCurrency = stringPreferencesKey("settings_base_currency")
        internal val BufferAmount = doublePreferencesKey("settings_buffer_amount")
        private val Salary = doublePreferencesKey("buckets_salary")
        private val SetAsideShare = doublePreferencesKey("buckets_set_aside_share")
        private val SalaryFromIncome = booleanPreferencesKey("buckets_salary_from_income")
        private val CarrySince = stringPreferencesKey("buckets_carry_since")

        private fun cardDismissedKey(cardId: String) = booleanPreferencesKey(cardId + CardDismissedSuffix)

        private fun Preferences.hidesAmounts(): Boolean =
            this[HideAmounts] ?: HideAmountsBefore.any { this[it] == true }

        // What the balance widget reads from the settings, besides the hidden amounts, and what it takes as
        // the app is left: the base currency, the corner radius, and what its Left a day comes from, which
        // is the setting that shows it on Home, the salary, what's set aside, and since when months carry over.
        private val BalanceWidgetSettings = listOf(
            ThemeName,
            ColorPaletteName,
            MinimalColors,
            AppLockEnabled,
            StartDayOfMonth,
            DateFormat,
            NumberFormat,
            AmountsToHide,
        )

        // The names backups use for the buckets (see SettingsInBackup for the settings).
        const val BackupSalary = "buckets_salary"
        const val BackupSetAsideShare = "buckets_set_aside_share"
        const val BackupSalaryFromIncome = "buckets_salary_from_income"
        const val BackupCarrySince = "buckets_carry_since"
    }
}

/** The names of the two settings that Hide amounts took the place of, on a phone and in a backup alike. */
internal val HideAmountsNamesBefore = listOf("hide_current_balance", "hide_income")

/** A month as written, "2026-06"; null when it isn't one. */
internal fun yearMonthOrNull(text: String): YearMonth? = try {
    YearMonth.parse(text)
} catch (_: DateTimeParseException) {
    null
}
