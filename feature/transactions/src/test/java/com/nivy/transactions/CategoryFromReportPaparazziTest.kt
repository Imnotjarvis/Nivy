package com.nivy.transactions

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.transactions.PageSample.Bank
import com.nivy.transactions.PageSample.Today24
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

/** Groceries' page, opened from a report over several months: in light and dark, in both color modes. */
@RunWith(TestParameterInjector::class)
class CategoryFromReportPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a category opened from a report`() = page(FromReport)

    @Test
    fun `snapshot a report's category with all its transactions deleted`() = page(
        FromReport.copy(
            content = FromReport.content.copy(balance = 0.0, expenses = 0.0, history = persistentListOf()),
        )
    )

    private fun page(state: TransactionsState) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Today24) {
                NivyMaterial3Preview(dark) {
                    SamplePage(state, withoutPeriod = true)
                }
            }
        }
    }

    private companion object {
        val Groceries = previewCategory("Groceries", color = Palette.Green, icon = "groceries", id = UUID(0, 77))

        val FromReport = PageSample.State.copy(
            content = PageSample.Content.copy(
                account = null,
                category = Groceries,
                categories = persistentListOf(Groceries),
                balance = -239.55,
                income = 0.0,
                expenses = 239.55,
                initWithTransactions = true,
                history = listOf(
                    spent(LocalDate.of(2026, 11, 21), 64.2),
                    spent(LocalDate.of(2026, 11, 7), 48.9),
                    spent(LocalDate.of(2026, 9, 19), 71.35),
                    spent(LocalDate.of(2026, 6, 13), 55.1),
                ).flatten().toImmutableList(),
                chart = null,
            ),
        )

        // A [day] with one payment.
        fun spent(day: LocalDate, amount: Double): List<TransactionHistoryItem> = listOf(
            TransactionHistoryDateDivider(day, income = 0.0, expenses = amount),
            TransactionHistoryEntry(
                previewTransaction(
                    type = TransactionType.EXPENSE,
                    account = Bank,
                    category = Groceries.id,
                    amount = amount,
                    time = day.atTime(LocalTime.of(17, 0)).toInstant(ZoneOffset.UTC),
                    title = "Esselunga",
                    id = UUID(9, day.toEpochDay()),
                )
            ),
        )
    }
}
