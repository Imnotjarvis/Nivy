package com.nivy.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Gray
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The transaction editor's foot as a new expense's title is typed: Add alone, at the end, in front of
 * the page's rows and over the phone's keyboard, a grey box here. In light and dark, in both color
 * modes.
 */
@RunWith(TestParameterInjector::class)
class EditTransactionBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the editor's foot over the phone's keyboard`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(theme, minimal = colors == Colors.Minimal) {
            OnPhone(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, keyboard = Keyboard) {
                Editor(
                    state = NewExpense.copy(initialTitle = "Milk"),
                    screen = EditTransactionScreen(null, TransactionType.EXPENSE, amount = 42.5),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(Keyboard)
                        .background(Gray)
                )
            }
        }
    }
}

// As tall as a phone's keyboard, from the screen's bottom edge.
private val Keyboard = 320.dp
