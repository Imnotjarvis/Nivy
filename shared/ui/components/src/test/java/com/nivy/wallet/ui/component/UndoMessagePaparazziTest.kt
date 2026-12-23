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
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Category
import com.nivy.design.system.colors.Palette
import com.nivy.domain.Undoable
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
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

    private companion object {
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 6, 12, 0))
        val Bank = previewAccount("Bank", Palette.Blue3, currency = "EUR")
        val Savings = previewAccount("Savings", Palette.Purple1, currency = "EUR")
        val Gym = previewCategory("Gym", Palette.Orange3)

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
