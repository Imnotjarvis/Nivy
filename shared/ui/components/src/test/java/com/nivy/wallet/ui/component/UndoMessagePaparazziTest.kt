package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.domain.Undoable
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountKind
import java.time.YearMonth
import java.util.UUID
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/** What the message over the page says of each thing that can be undone, in light and dark. */
@RunWith(TestParameterInjector::class)
class UndoMessagePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot what was paid, today and late, and what was received and moved`() = snapshotMessages(
        // Without a title it goes by its category; without either, by its amount alone.
        Undoable.Paid(payment("Rent", 650.0, at = "2026-11-01T09:00:00Z")),
        Undoable.Paid(payment(title = null, 45.0, category = Gym)),
        Undoable.Paid(payment(title = null, 25.0)),
        Undoable.Paid(payment("Salary", 2_400.0, type = TransactionType.INCOME, at = "2025-12-27T09:00:00Z")),
        Undoable.Paid(payment("Savings", 200.0, type = TransactionType.TRANSFER)),
    )

    @Test
    fun `snapshot what was skipped and added, a long name whole`() = snapshotMessages(
        Undoable.Skipped(listOf(payment("Phone bill", 25.0))),
        Undoable.Skipped(List(3) { payment("Phone bill", 25.0) }),
        Undoable.Skipped(listOf(payment("Home insurance with the theft and water damage cover", 1_250.0))),
        Undoable.AddedAutomatically(listOf(payment("Salary", 2_400.0, type = TransactionType.INCOME))),
        Undoable.QuickAdded(payment(title = null, 2.2)),
    )

    @Test
    fun `snapshot what was deleted, by its name, its amount or both`() = snapshotMessages(
        Undoable.DeletedTransaction(payment("Lunch", 12.5)),
        Undoable.DeletedPlannedPayment(Rent, Eur),
        Undoable.DeletedQuickAdd(coffee),
        Undoable.DeletedBudget(food),
    )

    @Test
    fun `snapshot what was deleted off a loan, an investment and the simulator, a chat cleared`() = snapshotMessages(
        Undoable.DeletedLoanPayment(CarPayment, Eur, AmountKind.Spending),
        Undoable.DeletedAccountValue(FundsWorth, Eur),
        Undoable.DeletedSimulation(newCar),
        Undoable.DeletedSimulationItem(solarPanels),
        Undoable.ClearedChat,
    )

    // One under the other, each as over the foot of a page of its own.
    private fun snapshotMessages(vararg done: Undoable) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    done.forEach {
                        BoxWithConstraints(Modifier.fillMaxWidth().height(168.dp)) {
                            UndoMessage(done = it, categories = persistentListOf(Gym), onUndo = {})
                        }
                    }
                }
            }
        }
    }

    private val coffee = QuickAdd(
        id = QuickAddId(UUID.randomUUID()),
        type = TransactionType.EXPENSE,
        account = Bank.id,
        toAccount = null,
        amount = null,
        category = null,
        title = NotBlankTrimmedString.unsafe("Coffee"),
        creditCard = null,
        orderNum = 0.0,
    )
    private val food = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Food"),
        amount = PositiveDouble.unsafe(400.0),
        categories = emptyList(),
        accounts = emptyList(),
        orderNum = 0.0,
    )
    private val newCar = Simulation(
        id = SimulationId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("New car"),
        currency = Eur,
        orderNum = 0.0,
    )
    private val solarPanels = SimulationItem(
        id = SimulationItemId(UUID.randomUUID()),
        simulation = newCar.id,
        title = NotBlankTrimmedString.unsafe("Solar panels"),
        on = true,
        kind = SimulationItemKind.Once(PositiveDouble.unsafe(6_000.0), YearMonth.of(2027, 3), income = false),
        orderNum = 0.0,
    )

    internal companion object {
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 6, 12, 0))
        val Bank = previewAccount("Bank", Palette.Blue3, currency = "EUR")
        val Savings = previewAccount("Savings", Palette.Purple1, currency = "EUR")
        val Gym = previewCategory("Gym", Palette.Orange3)
        val Eur = AssetCode.EUR

        val Rent = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = TransactionType.EXPENSE,
            account = Bank.id,
            toAccount = null,
            amount = PositiveDouble.unsafe(650.0),
            category = null,
            title = NotBlankTrimmedString.unsafe("Rent"),
            description = null,
            startDate = FixedTime.utcNow(),
            interval = null,
            endDate = null,
            creditCard = null,
        )

        val CarPayment = LoanRecord(
            id = LoanRecordId(UUID.randomUUID()),
            loan = LoanId(UUID.randomUUID()),
            amount = PositiveDouble.unsafe(200.0),
            note = null,
            dateTime = Instant.parse("2026-10-07T09:00:00Z"),
            interest = false,
            account = null,
            convertedAmount = null,
            type = LoanRecordType.DECREASE,
        )

        val FundsWorth = AccountValue(
            id = AccountValueId(UUID.randomUUID()),
            account = Savings.id,
            time = Instant.parse("2026-11-01T09:00:00Z"),
            value = NonNegativeDouble.unsafe(10_000.0),
            cash = NonNegativeDouble.unsafe(250.0),
        )

        fun payment(
            title: String?,
            amount: Double,
            type: TransactionType = TransactionType.EXPENSE,
            at: String = "2026-11-06T09:00:00Z",
            category: Category? = null,
        ) = previewTransaction(
            type = type,
            account = Bank,
            amount = amount,
            time = Instant.parse(at),
            title = title,
            category = category?.id,
            toAccount = Savings.takeIf { type == TransactionType.TRANSFER },
        )
    }
}
