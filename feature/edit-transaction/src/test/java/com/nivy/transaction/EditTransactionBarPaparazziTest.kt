package com.nivy.transaction

import androidx.compose.foundation.ExperimentalFoundationApi
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * The transaction editor's foot as a new expense opens: its amount, with no line under it, and
 * under that its bar, the toggle at the start and Add at the end, apart, with no line drawn through
 * them. Without the phone's bars, which the test would draw over them. In light and dark, in both
 * color modes.
 */
@OptIn(ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class EditTransactionBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the editor's amount and bar under a new expense`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = November7) {
                UI(
                    screen = EditTransactionScreen(null, TransactionType.EXPENSE, amount = 42.5),
                    state = SampleExpense.copy(
                        initialTitle = null,
                        description = null,
                        dateTime = null,
                        category = null,
                        transactionAssociatedTags = persistentListOf(),
                        repeatable = false,
                    ),
                    onEvent = {},
                )
            }
        }
    }
}

/** November 7, 2026, noon, in UTC. */
private val November7 = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
