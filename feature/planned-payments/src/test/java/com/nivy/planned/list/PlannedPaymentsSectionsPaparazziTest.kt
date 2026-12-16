package com.nivy.planned.list

import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.Palette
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
 * account is gone; and the page on a phone 360 dp wide.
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
                plan("Gym", 35.0, TransactionType.EXPENSE, category = null).copy(title = null),
                plan("Phone", 18.0, TransactionType.EXPENSE, account = GoneAccount),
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

    @Suppress("FunctionNaming")
    @androidx.compose.runtime.Composable
    private fun Page(
        oneTime: List<PlannedPaymentRule>,
        recurring: List<PlannedPaymentRule>,
        oneTimeExpanded: Boolean = true,
    ) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
            UI(
                state = PlannedPaymentsScreenState(
                    currency = "EUR",
                    categories = persistentListOf(Housing, Work, Insurance),
                    accounts = persistentListOf(Bank, Savings),
                    oneTimePlannedPayment = persistentListOf(*oneTime.toTypedArray()),
                    oneTimeIncome = oneTime.filter { it.type == TransactionType.INCOME }.sumOf { it.amount.value },
                    oneTimeExpenses = oneTime.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount.value },
                    recurringPlannedPayment = persistentListOf(*recurring.toTypedArray()),
                    recurringIncome = recurring.filter { it.type == TransactionType.INCOME }.sumOf { it.amount.value },
                    recurringExpenses = recurring.filter { it.type == TransactionType.EXPENSE }
                        .sumOf { it.amount.value },
                    isOneTimePaymentsExpanded = oneTimeExpanded,
                    isRecurringPaymentsExpanded = true,
                ),
            )
        }
    }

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
        )
        val Recurring = listOf(
            plan("Rent", 750.0, TransactionType.EXPENSE, endDate = Instant.parse("2027-11-30T12:00:00Z")),
            plan("Savings", 200.0, TransactionType.TRANSFER, category = null, toAccount = Savings.id),
            plan("Salary", 2_100.0, TransactionType.INCOME, Work.id, start = "2026-11-27T12:00:00Z"),
        )

        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
