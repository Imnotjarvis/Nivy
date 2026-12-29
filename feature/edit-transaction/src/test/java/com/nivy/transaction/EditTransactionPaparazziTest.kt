package com.nivy.transaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.isLight
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.Typed
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.ui.component.tags.ShowTagModal
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The transaction editor as it opens a new transaction, its amount being typed, and existing ones: paid
 * by card, left out of the statistics, a planned payment's, a transfer between currencies; with its
 * account and description sheets and its category and tag dialogs, its menu open, and on a narrow
 * phone. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class EditTransactionPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a new expense`() = shot {
        // Filled in from a quick add with its amount: a new one without asks for it at once.
        Editor(NewExpense, screen = EditTransactionScreen(null, TransactionType.EXPENSE, amount = 42.5))
    }

    @Test
    fun `snapshot a new expense as its amount is typed`() = shot {
        Editor(NewExpense.copy(amount = 0.0), screen = EditTransactionScreen(null, TransactionType.EXPENSE))
        Typed("12.50")
    }

    @Test
    fun `snapshot an expense`() = shot {
        Editor(SampleExpense)
    }

    @Test
    fun `snapshot an expense paid with a credit card`() = shot {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot an expense left out of the statistics`() = shot {
        Editor(Deposit)
    }

    @Test
    fun `snapshot a planned payment's occurrence`() = shot {
        Editor(PlannedRent)
    }

    @Test
    fun `snapshot an income`() = shot {
        Editor(Income)
    }

    // A loan record's: the loan sets its type, which the toolbar names without offering a change.
    @Test
    fun `snapshot a loan record`() = shot {
        Editor(LoanRecord)
    }

    @Test
    fun `snapshot a transfer with an exchange rate`() = shot {
        Editor(HolidayMoney)
    }

    @Test
    fun `snapshot a large transfer with an exchange rate`() = shot {
        Editor(
            HolidayMoney.copy(
                amount = 1_250.0,
                customExchangeRateState = HolidayMoney.customExchangeRateState.copy(convertedAmount = 1_350.0),
            )
        )
    }

    // A popup isn't drawn here: the menu's items in its surface, where it opens under its button.
    @Test
    fun `snapshot the toolbar menu`() = shot {
        Editor(PaidByCard)
        InPlaceMenu(Modifier.align(Alignment.TopEnd).padding(top = ToolbarMenuTop, end = ToolbarMenuEnd)) {
            EditorMenuItems(
                actions = editorActions(saved = true, repeatable = true, canBecomePlanned = false),
                onAction = {},
            )
        }
    }

    @Test
    fun `snapshot the account sheet`() = shot {
        EditorSheet(PaidByCard) { payWith = true }
    }

    @Test
    fun `snapshot the description sheet`() = shot {
        EditorSheet(SampleExpense) { description = true }
    }

    @Test
    fun `snapshot an expense paid with a credit card on a narrow phone`() = shot(phone = NarrowPhone) {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot a transfer with an exchange rate on a narrow phone`() = shot(phone = NarrowPhone) {
        Editor(HolidayMoney)
    }

    @Test
    fun `snapshot the category dialog`() = shot {
        Editor(SampleExpense)
        ChooseCategoryModal(
            visible = true,
            initialCategory = SampleGroceries,
            categories = SampleCategories,
            mostUsed = persistentListOf(SampleGroceries, SampleRent),
            showCategoryModal = {},
            onCategoryChanged = {},
            dismiss = {},
        )
    }

    @Test
    fun `snapshot the tag dialog`() = shot {
        Editor(SampleExpense)
        ShowTagModal(
            visible = true,
            allTagList = SampleTags,
            selectedTagList = persistentListOf(SampleHoliday.id),
            onDismiss = {},
            onTagAdd = {},
            onTagEdit = {},
            onTagDelete = {},
            onTagSelected = {},
            onTagDeSelected = {},
            // Focusing asks for the keyboard, and the screenshot tests' renderer can crash
            // starting it (the input method's latency tracker, on a thread it starts).
            focusSearch = false,
            onTagSearch = {},
        )
    }

    private fun shot(phone: DeviceConfig = phoneAt2x(), page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            OnPhone(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, content = page)
        }
    }
}

// A menu's items as the dropdown draws them: in its shape and color, with its edge in dark, raised as
// it is.
@Composable
private fun InPlaceMenu(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = if (colors.isLight()) null else BorderStroke(1.dp, colors.surfaceVariant),
        tonalElevation = MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .width(IntrinsicSize.Max),
            content = content,
        )
    }
}

// Where the menu opens: under the toolbar's menu button, its right edge on the button's.
private val ToolbarMenuTop = 108.dp
private val ToolbarMenuEnd = 84.dp
