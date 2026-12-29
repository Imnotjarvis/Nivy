package com.nivy.transactions

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What an account's page asks before deleting it, with a budget that goes too: in light and dark, in both
 * color modes. Without the system bars, which would be drawn over the question's buttons.
 */
@RunWith(TestParameterInjector::class)
class DeleteQuestionPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the first question before an account is deleted`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = PageSample.Today24) {
                SamplePage(
                    PageSample.State.copy(deleteModalVisible = true, budgetsDeletedToo = persistentListOf("Bank fees")),
                )
            }
        }
    }
}
