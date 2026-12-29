package com.nivy.wallet.ui.component.transaction

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * What Skip all asks of three overdue payments: in light and dark, in both color modes. Without the system
 * bars, which would be drawn over the question's buttons.
 */
@RunWith(TestParameterInjector::class)
class SkipAllModalPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot what Skip all asks`() {
        val bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val overdue = List(3) {
            previewTransaction(TransactionType.EXPENSE, bank, amount = 45.0, settled = false, id = UUID(1, it.toLong()))
        }.toImmutableList()

        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                SkipAllModal(visible = true, overdue = overdue, dismiss = {}, onSkip = {})
            }
        }
    }
}
