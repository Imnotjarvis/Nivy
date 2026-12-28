package com.nivy.onboarding.steps

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.previewCategory
import org.junit.Test

/** Onboarding's steps have their arrow where every page has it, with Skip beside it and without. */
class OnboardingHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the import choice's arrow is where every page has it`() = assertArrow {
        OnboardingType(onStartImport = {}, onStartFresh = {})
    }

    @Test
    fun `the currency step's arrow is where every page has it`() = assertArrow {
        OnboardingSetCurrency(preselectedCurrency = NivyCurrency.getDefault(), onSetCurrency = {})
    }

    @Test
    fun `the arrow of a step that can be skipped is where every page has it`() = assertArrow {
        OnboardingCategories(suggestions = emptyList(), categories = emptyList())
    }

    @Test
    fun `the arrow stays there once one is added and Skip goes`() = assertArrow {
        OnboardingCategories(suggestions = emptyList(), categories = listOf(previewCategory("Groceries")))
    }

    private fun assertArrow(step: @Composable BoxWithConstraintsScope.() -> Unit) =
        assertHeader(hasTitle = false) { NivyPreview { step() } }
}
