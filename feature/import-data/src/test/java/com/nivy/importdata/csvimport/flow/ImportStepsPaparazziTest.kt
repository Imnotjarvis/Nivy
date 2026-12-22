package com.nivy.importdata.csvimport.flow

import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.importdata.csvimport.ImportSource
import com.nivy.importdata.csvimport.flow.instructions.ImportInstructions
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/** Cashew's steps and the wait, in light and dark, and a backup's steps from onboarding, with its Skip. */
@RunWith(TestParameterInjector::class)
class ImportStepsPaparazziTest : PaparazziScreenshotTest() {

    @Test
    fun `snapshot Cashew's steps`(@TestParameter theme: PaparazziTheme) = page(theme) {
        ImportInstructions(hasSkip = false, onSkip = {}, onChooseFile = {}, source = ImportSource.CASHEW)
    }

    @Test
    fun `snapshot a backup's steps, from onboarding`() = page(PaparazziTheme.Light) {
        ImportInstructions(hasSkip = true, onSkip = {}, onChooseFile = {}, source = ImportSource.NIVY)
    }

    @Test
    fun `snapshot the wait`(@TestParameter theme: PaparazziTheme) = page(theme) {
        ImportProcessing(progressPercent = 49, title = R.string.importing_the_cashew_file)
    }

    private fun page(theme: PaparazziTheme, content: @Composable () -> Unit) = snapshot(theme) {
        NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) { content() }
    }
}
