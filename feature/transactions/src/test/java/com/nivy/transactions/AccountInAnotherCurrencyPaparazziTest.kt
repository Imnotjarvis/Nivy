package com.nivy.transactions

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/**
 * An account in dollars when the base currency is the euro: its balance, and under it the same in
 * euros, both in the header's text color, not the account's. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class AccountInAnotherCurrencyPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot an account in another currency, its balance also in the base currency`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = November7) {
                NivyMaterial3Preview(dark) {
                    UI(
                        screen = TransactionsScreen(accountId = Abroad.id.value),
                        period = TimePeriod(month = Month.monthsList()[10], year = 2026),
                        baseCurrency = "EUR",
                        currency = "USD",
                        skipAllModalVisible = false,
                        onSkipAllModalVisible = {},
                        account = Abroad,
                        category = null,
                        updateAccountNameConfirmation = {},
                        enableDeletionButton = true,
                        categories = persistentListOf(),
                        accounts = persistentListOf(Abroad),
                        balance = 1_200.0,
                        balanceBaseCurrency = 1_104.6,
                        income = 0.0,
                        expenses = 45.2,
                        choosePeriodModal = null,
                        history = persistentListOf(
                            // The day's total is in the base currency.
                            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 5), income = 0.0, expenses = 41.61),
                            TransactionHistoryEntry(Groceries),
                        ),
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onSetPeriod = {},
                        onEditAccount = { _, _, _ -> },
                        onEditCategory = {},
                        onDelete = {},
                        deleteModal1Visible = false,
                        onDeleteModal1Visible = {},
                        onChoosePeriodModal = {},
                    )
                }
            }
        }
    }

    private companion object {
        // Stored colors are the palette's own: minimal colors turn them grey where they're drawn.
        val Abroad = previewAccount(
            "Savings abroad",
            color = Palette.Green,
            icon = "bank",
            currency = "USD",
            id = UUID(0, 30),
        )

        val Groceries = previewTransaction(
            type = TransactionType.EXPENSE,
            account = Abroad,
            amount = 45.2,
            time = Instant.parse("2026-11-05T18:00:00Z"),
            title = "Groceries",
            id = UUID(0, 31),
        )

        /** November 7, 2026, noon, in UTC. */
        val November7 = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}
