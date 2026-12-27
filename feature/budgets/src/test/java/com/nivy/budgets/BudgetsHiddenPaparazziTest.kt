package com.nivy.budgets

import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * Budgets while only the income is hidden, in light: the salary, what's set aside and what's left in
 * asterisks, without the bars and the shares that would tell them, and what's spent as ever.
 */
class BudgetsHiddenPaparazziTest : PaparazziScreenshotTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `snapshot the running month with only its income hidden`() {
        AmountPrivacy.groups = setOf(AmountGroup.INCOME)
        AmountPrivacy.hidden = true

        snapshot(PaparazziTheme.Light) {
            BudgetScreenUiTest(isDark = false)
        }
    }
}
