package com.nivy.widget.balance

import android.content.Context
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.localDate
import com.nivy.data.model.Account
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.domain.usecase.split.LeftADayUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletIncomeExpenseUseCase
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.domain.pure.data.periodMonths
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.flowKind
import com.nivy.wallet.utils.formatLocal
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * What the balance widget shows: whether the app is locked, the balance, this month's income and
 * expenses, the month's name and what's left to spend a day in it, which amounts the settings hide,
 * and the format they write numbers in. All read from what's stored, not from what the app's screens
 * hold, so it's the same in a process started for the widget alone.
 */
class WalletBalanceWidgetNumbers @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appPreferences: AppPreferences,
    private val currencyRepository: CurrencyRepository,
    private val walletBalanceUseCase: WalletBalanceUseCase,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val walletIncomeExpenseUseCase: WalletIncomeExpenseUseCase,
    private val categoryRepository: CategoryRepository,
    private val leftADayUseCase: LeftADayUseCase,
    private val features: Features,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val resourceProvider: ResourceProvider,
) {
    /**
     * Kept for the widget to draw, through an update of the app too: a value it was kept without, as one added
     * since, is as it is here. Not so one that hides amounts: without it nothing that was kept is drawn, as it
     * could be an amount that should be hidden.
     */
    @Serializable
    data class Shown(
        @Required val appLocked: Boolean = false,
        val currency: String = "USD",
        val balance: Double = 0.0,
        val income: Double = 0.0,
        val expense: Double = 0.0,
        // The month the income and expenses are summed over, as Home's month chip names it.
        val period: String = "",
        // The same month in a sentence: "in December", or "since Nov 25" when months start on another day.
        val inMonth: String = "",
        // And with its name or its day short, for where there's less room: "in Dec".
        val inMonthShort: String = "",
        // What's left to spend a day, as Home says it; null when Home has no line for it.
        val leftADay: LeftADay? = null,
        // The groups of amounts hidden now: none while Hide amounts is off.
        @Required val hidden: Set<AmountGroup> = emptySet(),
        // Whether what the income and the expenses come to hides its sign, as they hide.
        @Required val hidesFlowSign: Boolean = false,
        val numberFormat: NumberDisplayFormat = NumberDisplayFormat.Default,
    )

    suspend fun load(): Shown {
        val currency = currencyRepository.getBaseCurrency().code
        // This month with the person's start day: not the month the app happens to show, nor the
        // default start day a process started for the widget alone would have.
        val startDayOfMonth = appPreferences.startDayOfMonth()
        val period = TimePeriod.currentMonth(startDayOfMonth, timeProvider)
        val month = period.range(startDayOfMonth)
        val accounts = accountRepository.findAll()
        val incomeExpense = walletIncomeExpenseUseCase.incomeExpense(
            baseCurrency = currency,
            accounts = accounts,
            range = month,
        )
        val named = monthName(period, month, startDayOfMonth)
        val toHide = if (appPreferences.hideAmounts.first()) appPreferences.amountsToHide.first() else emptySet()
        return Shown(
            appLocked = appPreferences.isAppLockEnabled(),
            currency = currency,
            balance = walletBalanceUseCase.balance(baseCurrency = currency).toDouble(),
            income = incomeExpense.income.toDouble(),
            expense = incomeExpense.expense.toDouble(),
            period = named.name,
            inMonth = named.inSentence,
            inMonthShort = named.inShortSentence,
            leftADay = leftADay(startDayOfMonth, accounts, currency),
            hidden = hidden(toHide, incomeExpense),
            hidesFlowSign = hidesFlowSign(toHide, incomeExpense),
            numberFormat = appPreferences.numberFormat.first(),
        )
    }

    // As Home asks for it, and only while its line is on there.
    private suspend fun leftADay(startDayOfMonth: Int, accounts: List<Account>, currency: String): LeftADay? {
        if (!features.leftADayOnHome.isEnabled(context)) return null
        return leftADayUseCase.leftADay(
            startDayOfMonth = startDayOfMonth,
            accounts = accounts,
            categories = categoryRepository.findAll(),
            baseCurrency = currency,
        )
    }

    // With the groups to hide, a month's side that says a balance: all it has is what an account was added with.
    private fun hidden(toHide: Set<AmountGroup>, month: IncomeExpensePair): Set<AmountGroup> {
        if (toHide.isEmpty()) return emptySet()
        return toHide + listOfNotNull(
            AmountGroup.INCOME.takeIf { month.incomeKind == AmountKind.Mixed },
            AmountGroup.SPENDING.takeIf { month.expenseKind == AmountKind.Mixed },
        )
    }

    // The cash flow's sign hides as on Home (AmountPrivacy.hidesSign), but by the settings read here: with some
    // amounts hidden and others showing, it would tell which of the income and the expenses is larger.
    private fun hidesFlowSign(toHide: Set<AmountGroup>, month: IncomeExpensePair): Boolean {
        val comesFrom = when (flowKind(month.incomeKind, month.expenseKind)) {
            AmountKind.Mixed -> AmountGroup.All
            else -> setOf(AmountGroup.INCOME, AmountGroup.SPENDING)
        }
        return toHide != AmountGroup.All && toHide.any { it in comesFrom }
    }

    /**
     * How long from [since] until what the widget shows changes by itself: as the next month starts,
     * by the person's start day, or before it, as a transaction paid ahead of its date comes into the
     * balance; and with [leftADay], as the next day starts, as there's then a day less to spend it on.
     * A transaction dated at [since] is in the balance already, so a redraw at its time doesn't wait
     * for it again.
     */
    suspend fun untilNextRedraw(since: Instant, leftADay: LeftADay?): Duration {
        // The day the numbers were read, and its month: midnight may have passed since.
        val today = with(timeConverter) { since.toLocalDate() }
        val month = periodMonths(today, today, appPreferences.startDayOfMonth()).single()
        val nextStart = if (leftADay != null) today.nextDay() else month.monthLast.nextDay()
        val comesIn = transactionRepository.balanceChanges(since, nextStart).firstOrNull { it.time > since }?.time
        return Duration.between(since, comesIn ?: nextStart)
    }

    private fun LocalDate.nextDay(): Instant = with(timeConverter) { plusDays(1).atStartOfDay().toUTC() }

    private fun TimePeriod.range(startDayOfMonth: Int): ClosedTimeRange = toRange(
        startDateOfMonth = startDayOfMonth,
        timeConverter = timeConverter,
        timeProvider = timeProvider,
    ).toCloseTimeRange()

    private class MonthName(val name: String, val inSentence: String, val inShortSentence: String)

    // As Home's month chip names this month (TimePeriod.toDisplayShort): its name when months
    // start on the 1st, otherwise its first and last days, as the app writes a range in the format
    // the settings choose: the last with its year whenever the first has its own. In a sentence it's
    // the month the name says, or the days since the first: short, without a year that goes without saying.
    private suspend fun monthName(period: TimePeriod, month: ClosedTimeRange, startDayOfMonth: Int): MonthName {
        val nameRes = period.month?.nameRes
        val first = month.from.localDate(timeConverter)
        if (startDayOfMonth == 1 && nameRes != null) {
            val name = resourceProvider.getString(nameRes)
            return MonthName(
                name = name,
                inSentence = resourceProvider.getString(R.string.widget_in_month, name),
                inShortSentence = resourceProvider.getString(R.string.widget_in_month, first.formatLocal("MMM")),
            )
        }
        val format = appPreferences.dateFormat.first()
        val today = timeProvider.localDateNow()
        val last = month.to.localDate(timeConverter).written(format, today, withYear = first.year != today.year)
        fun since(day: String) = resourceProvider.getString(R.string.widget_since_day, day)
        return MonthName(
            name = "${first.written(format, today)}$Dash$last",
            inSentence = since(first.written(format, today)),
            inShortSentence = since(first.written(format, today = first)),
        )
    }
}

// A date as the app's TimeFormatter writes one without its weekday: in English, as the app is,
// and without its year where the format leaves this year's out, unless it's [withYear].
private fun LocalDate.written(format: DateDisplayFormat, today: LocalDate, withYear: Boolean = false): String =
    format(DateTimeFormatter.ofPattern(format.pattern(currentYear = year == today.year && !withYear), Locale.ENGLISH))
