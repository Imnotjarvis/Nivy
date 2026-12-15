package com.nivy.onboarding.steps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Onboarding's currency and categories steps: the currency's main action, and the suggestions
 * with their Add new; in light and dark, in both color modes.
 */
@OptIn(ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class OnboardingStepsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the currency step`() = shot {
        OnboardingSetCurrency(preselectedCurrency = NivyCurrency.getDefault(), onSetCurrency = {})
    }

    @Test
    fun `snapshot the categories step, with suggestions and none added yet`() = shot {
        OnboardingCategories(suggestions = Suggestions, categories = emptyList())
    }

    private fun shot(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT) {
                content()
            }
        }
    }
}

// Some of the categories onboarding suggests, in the palette's colors.
private val Suggestions = listOf(
    CreateCategoryData(name = "Food & Drinks", color = Palette.Green, icon = "fooddrink"),
    CreateCategoryData(name = "Bills & Fees", color = Palette.Red, icon = "bills"),
    CreateCategoryData(name = "Transport", color = Palette.Orange, icon = "transport"),
    CreateCategoryData(name = "Groceries", color = Palette.Green, icon = "groceries"),
    CreateCategoryData(name = "Entertainment", color = Palette.Orange, icon = "game"),
    CreateCategoryData(name = "Shopping", color = Palette.Nivy, icon = "shopping"),
)
