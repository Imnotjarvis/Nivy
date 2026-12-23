package com.nivy.planned.list

import androidx.compose.ui.graphics.Color
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.CategoryId
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewPlannedPaymentRule
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The planned payments as they're due, whenever each started: a phone bill overdue, the salary, the
 * rent, which ends, and a transfer on the same day, and a yearly insurance with what it comes to a month.
 */
@RunWith(TestParameterInjector::class)
class PlannedPaymentsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the recurring payments, the soonest first`() = snapshot(theme, colors == Colors.Minimal) {
        NivyPreview(
            theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
            timeProvider = FixedTime,
        ) {
            UI(
                state = PlannedPaymentsScreenState(
                    currency = "EUR",
                    categories = persistentListOf(Housing, Work, Insurance),
                    accounts = persistentListOf(Bank, Savings),
                    oneTimePlannedPayment = persistentListOf(),
                    oneTimeIncome = 0.0,
                    oneTimeExpenses = 0.0,
                    recurringPlannedPayment = persistentListOf(
                        listed(Phone, next = at("2026-12-03"), overdueSince = at("2026-11-03")),
                        listed(Salary, next = at("2026-11-27")),
                        listed(Rent, next = at("2026-12-01")),
                        listed(Transfer, next = at("2026-12-01")),
                        listed(CarInsurance, next = at("2027-03-12")),
                    ),
                    // A transfer counts for neither, and the insurance for a twelfth.
                    recurringIncome = 2_100.0,
                    recurringExpenses = 808.52,
                    isOneTimePaymentsExpanded = true,
                    isRecurringPaymentsExpanded = true,
                ),
            )
        }
    }

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Savings =
            previewAccount("Savings", color = Palette.Green, icon = "safe", currency = "EUR", id = UUID(0, 11))
        val Housing = category("Housing", Palette.Orange, 20)
        val Work = category("Work", Palette.Green, 21)
        val Insurance = category("Insurance", Palette.Purple1, 22)

        val Phone = plan("Phone", 18.0, TransactionType.EXPENSE, category = null, start = "2025-05-03")
        val Salary = plan("Salary", 2_100.0, TransactionType.INCOME, Work.id, start = "2024-01-27")
        val Rent = plan("Rent", 750.0, TransactionType.EXPENSE, Housing.id, start = "2024-12-01")
            .copy(endDate = at("2027-11-30"))
        val Transfer = plan("Savings", 200.0, TransactionType.TRANSFER, category = null, start = "2025-02-01")
            .copy(toAccount = Savings.id)
        val CarInsurance = plan(
            "Car insurance",
            486.2,
            TransactionType.EXPENSE,
            Insurance.id,
            start = "2025-03-12",
            every = IntervalType.YEAR,
        )

        fun category(name: String, color: Color, id: Long) = previewCategory(name, color, id = UUID(0, id))

        fun plan(
            title: String,
            amount: Double,
            type: TransactionType,
            category: CategoryId?,
            start: String,
            every: IntervalType = IntervalType.MONTH,
        ) = previewPlannedPaymentRule(
            account = Bank.id,
            title = title,
            category = category,
            amount = amount,
            startDate = at(start),
            type = type,
            interval = 1 to every,
        )

        // Noon of [date], in UTC.
        fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")

        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))
    }
}
