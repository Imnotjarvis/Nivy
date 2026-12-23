package com.nivy.home

import androidx.compose.runtime.Composable
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/** Home with the month's [stats], nothing by default. */
@Composable
fun HomeUiTest(isDark: Boolean, stats: IncomeExpensePair = IncomeExpensePair.zero()) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        NivyMaterial3Preview(isDark) {
            HomeUi(uiState = SampleHomeState.copy(stats = stats), onEvent = {})
        }
    }
}

/** Home in January 2023 with nothing in it. */
internal val SampleHomeState = HomeState(
    baseData = AppBaseData(
        baseCurrency = "",
        accounts = persistentListOf(),
        categories = persistentListOf()
    ),
    balance = BigDecimal.ZERO,
    balanceLoaded = true,
    customerJourneyCards = persistentListOf(),
    history = persistentListOf(),
    historyLoaded = true,
    stats = IncomeExpensePair.zero(),
    statsLoaded = true,
    upcoming = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    overdue = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    period = TimePeriod(month = Month.monthsList().first(), year = 2023),
    contentPeriod = TimePeriod(month = Month.monthsList().first(), year = 2023),
    shouldShowAccountSpecificColorInTransactions = false
)

/** The day [FullHome] is of: January 24, 2023, noon, in UTC. */
internal val FullHomeDay = FixedTimeProvider(LocalDateTime.of(2023, 1, 24, 12, 0))

private val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 20))
private val Savings = previewAccount("Savings", color = Palette.Purple1, currency = "EUR", id = UUID(0, 21))

/**
 * Home with an amount everywhere it has one: the balance, the month's totals and what they come to,
 * a payment upcoming, two overdue, and days with money in, money out and a transfer.
 */
internal val FullHome = SampleHomeState.copy(
    baseData = SampleHomeState.baseData.copy(baseCurrency = "EUR", accounts = persistentListOf(Bank, Savings)),
    balance = BigDecimal("4812.35"),
    stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("1187.65")),
    leftADay = LeftADay(34.72, lastDay = false),
    upcoming = DueSection(
        trns = persistentListOf(transaction(1, TransactionType.EXPENSE, 45.0, "Gym", day = 28, settled = false)),
        stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal("45")),
        expanded = true,
    ),
    overdue = DueSection(
        trns = persistentListOf(
            transaction(2, TransactionType.INCOME, 120.0, "Refund", day = 20, settled = false),
            transaction(3, TransactionType.EXPENSE, 9.99, "Music", day = 21, settled = false),
        ),
        stats = IncomeExpensePair(income = BigDecimal("120"), expense = BigDecimal("9.99")),
        expanded = false,
    ),
    history = persistentListOf(
        TransactionHistoryDateDivider(LocalDate.of(2023, 1, 23), income = 0.0, expenses = 56.5),
        TransactionHistoryEntry(transaction(4, TransactionType.EXPENSE, 42.5, "Supermarket", day = 23)),
        TransactionHistoryEntry(transaction(5, TransactionType.EXPENSE, 14.0, "Lunch", day = 23)),
        TransactionHistoryDateDivider(LocalDate.of(2023, 1, 20), income = 2_400.0, expenses = 0.0),
        TransactionHistoryEntry(transaction(6, TransactionType.INCOME, 2_400.0, "January salary", day = 20)),
        TransactionHistoryEntry(transaction(7, TransactionType.TRANSFER, 300.0, "Put aside", day = 20)),
    ),
)

// Bank's own, or to Savings when it's a transfer.
private fun transaction(
    id: Long,
    type: TransactionType,
    amount: Double,
    title: String,
    day: Int,
    settled: Boolean = true,
) = previewTransaction(
    type = type,
    account = Bank,
    toAccount = Savings.takeIf { type == TransactionType.TRANSFER },
    amount = amount,
    time = LocalDate.of(2023, 1, day).atTime(12, 0).toInstant(ZoneOffset.UTC),
    settled = settled,
    title = title,
    id = UUID(1, id),
)
