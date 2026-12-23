package com.nivy.planned.list

import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.planned.monthlyAmount
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewPlannedPaymentRule
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The planned payments' two sections as panels: both open, the one-time payments first; the
 * one-time payments folded; a plan without a title, its chips in the title's place, and one whose
 * account is gone, with nothing left to pay; a one-time payment overdue, a last one overdue, and
 * ones every 2 weeks and every 3 months; and the page on a phone 360 dp wide.
 */
class PlannedPaymentsSectionsPaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot both sections, the one-time payments first`() = snapshot(PaparazziTheme.Light) {
        Page(oneTime = OneTime, recurring = Recurring)
    }

    @Test
    fun `snapshot the one-time payments folded`() = snapshot(PaparazziTheme.Light) {
        Page(oneTime = OneTime, recurring = Recurring, oneTimeExpanded = false)
    }

    @Test
    fun `snapshot a plan without a title and one whose account is gone`() = snapshot(PaparazziTheme.Light) {
        Page(
            oneTime = persistentListOf(),
            recurring = listOf(
                listed(plan("Gym", 35.0, TransactionType.EXPENSE, category = null).copy(title = null)),
                listed(plan("Phone", 18.0, TransactionType.EXPENSE, account = GoneAccount), next = null),
            ),
        )
    }

    @Test
    fun `snapshot payments overdue, and ones every 2 weeks and every 3 months`() = snapshot(PaparazziTheme.Light) {
        Page(
            oneTime = listOf(
                listed(
                    plan("Dentist", 90.0, TransactionType.EXPENSE, category = null, start = "2026-11-10T12:00:00Z")
                        .copy(interval = null),
                    next = null,
                    overdueSince = Instant.parse("2026-11-10T12:00:00Z"),
                ),
            ),
            recurring = listOf(
                listed(
                    plan("Course", 120.0, TransactionType.EXPENSE, endDate = Instant.parse("2026-11-12T12:00:00Z")),
                    next = null,
                    overdueSince = Instant.parse("2026-11-12T12:00:00Z"),
                ),
                listed(plan("Cleaning", 40.0, TransactionType.EXPENSE).every(2, IntervalType.WEEK)),
                listed(plan("Water", 66.0, TransactionType.EXPENSE).every(3, IntervalType.MONTH)),
            ),
        )
    }

    @Test
    fun `snapshot the page on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            Page(oneTime = OneTime, recurring = Recurring)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Page(
        oneTime: List<ListedPlan>,
        recurring: List<ListedPlan>,
        oneTimeExpanded: Boolean = true,
    ) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
            UI(
                state = PlannedPaymentsScreenState(
                    currency = "EUR",
                    categories = persistentListOf(Housing, Work, Insurance),
                    accounts = persistentListOf(Bank, Savings),
                    oneTimePlannedPayment = persistentListOf(*oneTime.toTypedArray()),
                    oneTimeIncome = oneTime.total(TransactionType.INCOME),
                    oneTimeExpenses = oneTime.total(TransactionType.EXPENSE),
                    recurringPlannedPayment = persistentListOf(*recurring.toTypedArray()),
                    recurringIncome = recurring.total(TransactionType.INCOME),
                    recurringExpenses = recurring.total(TransactionType.EXPENSE),
                    isOneTimePaymentsExpanded = oneTimeExpanded,
                    isRecurringPaymentsExpanded = true,
                ),
            )
        }
    }

    private fun List<ListedPlan>.total(type: TransactionType) =
        filter { it.rule.type == type }.sumOf { it.rule.monthlyAmount() }

    private fun PlannedPaymentRule.every(n: Int, type: IntervalType) =
        copy(interval = PlannedPaymentInterval(PositiveInt.unsafe(n), type))

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Savings =
            previewAccount("Savings", color = Palette.Green, icon = "safe", currency = "EUR", id = UUID(0, 11))
        val GoneAccount = AccountId(UUID(0, 99))
        val Housing = category("Housing", Palette.Orange, 20)
        val Work = category("Work", Palette.Green, 21)
        val Insurance = category("Insurance", Palette.Purple1, 22)

        fun category(name: String, color: Color, id: Long) = previewCategory(name, color, id = UUID(0, id))

        fun plan(
            title: String,
            amount: Double,
            type: TransactionType,
            category: com.nivy.data.model.CategoryId? = Housing.id,
            account: AccountId = Bank.id,
            start: String = "2026-12-01T12:00:00Z",
            monthly: Boolean = true,
            endDate: Instant? = null,
            toAccount: AccountId? = null,
        ) = previewPlannedPaymentRule(
            account = account,
            title = title,
            category = category,
            amount = amount,
            startDate = Instant.parse(start),
            type = type,
            interval = (1 to IntervalType.MONTH).takeIf { monthly },
            endDate = endDate,
            toAccount = toAccount,
        )

        val OneTime = listOf(
            plan(
                "Car insurance",
                486.20,
                TransactionType.EXPENSE,
                Insurance.id,
                start = "2026-12-12T12:00:00Z",
                monthly = false,
            ),
            plan("Tax refund", 312.0, TransactionType.INCOME, Work.id, start = "2027-01-20T12:00:00Z", monthly = false),
        ).map(::listed)
        val Recurring = listOf(
            plan("Salary", 2_100.0, TransactionType.INCOME, Work.id, start = "2026-11-27T12:00:00Z"),
            plan("Rent", 750.0, TransactionType.EXPENSE, endDate = Instant.parse("2027-11-30T12:00:00Z")),
            plan("Savings", 200.0, TransactionType.TRANSFER, category = null, toAccount = Savings.id),
        ).map(::listed) + listed(
            plan("Licence", 60.0, TransactionType.EXPENSE, Work.id, start = "2027-01-04T12:00:00Z")
                .copy(interval = PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.YEAR))
        )

        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
