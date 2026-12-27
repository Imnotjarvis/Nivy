package com.nivy.widget.balance

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletIncomeExpenseUseCase
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.utils.AmountKind
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * What the balance widget shows, and how: whether the app is locked, the balance, this month's
 * income and expenses and the month's name, which amounts the settings hide, the format they write
 * numbers in, and the theme and colors they choose. All read from what's stored, not from what the
 * app's screens hold, so it's the same in a process started for the widget alone.
 */
class WalletBalanceWidgetNumbers @Inject constructor(
    private val appPreferences: AppPreferences,
    private val currencyRepository: CurrencyRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val walletIncomeExpenseUseCase: WalletIncomeExpenseUseCase,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val resourceProvider: ResourceProvider,
) {
    data class Shown(
        val appLocked: Boolean,
        val currency: String,
        val balance: Double,
        val income: Double,
        val expense: Double,
        // The month the income and expenses are summed over, as Home's month chip names it.
        val period: String,
        // The groups of amounts hidden now: none while Hide amounts is off.
        val hidden: Set<AmountGroup>,
        val numberFormat: NumberDisplayFormat,
        val theme: Theme,
        val palette: ColorPalette,
        val minimalColors: Boolean,
    )

    suspend fun load(): Shown {
        val currency = currencyRepository.getBaseCurrency().code
        // This month with the person's start day: not the month the app happens to show, nor the
        // default start day a process started for the widget alone would have.
        val startDayOfMonth = appPreferences.startDayOfMonth()
        val period = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
        val month = period.range(startDayOfMonth)
        val incomeExpense = walletIncomeExpenseUseCase.incomeExpense(
            baseCurrency = currency,
            accounts = accountRepository.findAll(),
            range = month,
        )
        return Shown(
            appLocked = appPreferences.isAppLockEnabled(),
            currency = currency,
            balance = walletBalanceUseCase.balance(baseCurrency = currency).toDouble(),
            income = incomeExpense.income.toDouble(),
            expense = incomeExpense.expense.toDouble(),
            period = periodName(period, month, startDayOfMonth),
            hidden = hidden(incomeExpense),
            numberFormat = appPreferences.numberFormat.first(),
            // Until onboarding saves a theme, the app follows the phone's light or dark.
            theme = appPreferences.settings()?.theme ?: Theme.AUTO,
            palette = appPreferences.colorPalette.first(),
            minimalColors = appPreferences.minimalColors.first(),
        )
    }

    // With the groups to hide, a month's side that says a balance: all it has is what an account was added with.
    private suspend fun hidden(month: IncomeExpensePair): Set<AmountGroup> {
        if (!appPreferences.hideAmounts.first()) return emptySet()
        return appPreferences.amountsToHide.first() + listOfNotNull(
            AmountGroup.INCOME.takeIf { month.incomeKind == AmountKind.Mixed },
            AmountGroup.SPENDING.takeIf { month.expenseKind == AmountKind.Mixed },
        )
    }

    /**
     * How long until what the widget shows changes by itself: as the next month starts, by the
     * person's start day, or before it, as a transaction paid ahead of its date comes into the
     * balance. One dated now is in it already, so a redraw at its time doesn't wait for it again.
     */
    suspend fun untilNextRedraw(): Duration {
        val now = timeProvider.utcNow()
        val startDayOfMonth = appPreferences.startDayOfMonth()
        val month = TimePeriod.currentMonth(startDayOfMonth, timeProvider).range(startDayOfMonth)
        val nextMonth = with(timeConverter) { month.to.toLocalDate().plusDays(1).atStartOfDay().toUTC() }
        val comesIn = transactionRepository.balanceChanges(now, nextMonth).firstOrNull { it.time > now }?.time
        return Duration.between(now, comesIn ?: nextMonth)
    }

    private fun TimePeriod.range(startDayOfMonth: Int): ClosedTimeRange = toRange(
        startDateOfMonth = startDayOfMonth,
        timeConverter = timeConverter,
        timeProvider = timeProvider,
    ).toCloseTimeRange()

    // As Home's month chip names this month (TimePeriod.toDisplayShort): its name when months
    // start on the 1st, otherwise its first and last days, as the app writes a range in the format
    // the settings choose: the last with its year whenever the first has its own.
    private suspend fun periodName(period: TimePeriod, month: ClosedTimeRange, startDayOfMonth: Int): String {
        val name = period.month?.nameRes
        if (startDayOfMonth == 1 && name != null) return resourceProvider.getString(name)
        val format = appPreferences.dateFormat.first()
        val today = timeProvider.localDateNow()
        return with(timeConverter) {
            val first = month.from.toLocalDate()
            val last = month.to.toLocalDate()
            "${first.written(format, today)} - ${last.written(format, today, withYear = first.year != today.year)}"
        }
    }
}

// A date as the app's TimeFormatter writes one without its weekday: in English, as the app is,
// and without its year where the format leaves this year's out, unless it's [withYear].
private fun LocalDate.written(format: DateDisplayFormat, today: LocalDate, withYear: Boolean = false): String =
    format(DateTimeFormatter.ofPattern(format.pattern(currentYear = year == today.year && !withYear), Locale.ENGLISH))
