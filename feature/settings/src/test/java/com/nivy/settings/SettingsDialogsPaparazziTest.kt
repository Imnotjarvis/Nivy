package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.modal.ChooseStartDateOfMonthModal
import com.nivy.wallet.ui.theme.modal.startDayOfMonthLine
import com.nivy.wallet.utils.AppNumberFormat
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.util.Locale

/**
 * The settings' option dialogs, each with an option chosen: in light and dark, in both color modes.
 * The start day of the month's wheel on the 25th, and at its two ends. Insights' key, without one
 * and with one kept, and its model.
 * Without the system bars, which would be drawn over a dialog's row of buttons.
 */
@RunWith(TestParameterInjector::class)
class SettingsDialogsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    // Light chosen; the phone's theme last.
    @Test
    fun `snapshot the theme dialog`() = shot {
        ChooseThemeModal(visible = true, selected = Theme.LIGHT, dismiss = {}, onSelect = {})
    }

    @Test
    fun `snapshot the date format dialog`() = shot {
        ChooseDateFormatModal(visible = true, selected = DateDisplayFormat.entries.first(), dismiss = {}, onSelect = {})
    }

    // Like my phone chosen, on a phone in Italian, though the app is in English: its example in grey.
    @Test
    fun `snapshot the number format dialog`() = numberFormatShot(NumberDisplayFormat.PHONE)

    // The decimal comma chosen: the phone's example still beside its name, on an outlined row.
    @Test
    fun `snapshot the number format dialog, the comma chosen`() = numberFormatShot(NumberDisplayFormat.COMMA)

    private fun numberFormatShot(chosen: NumberDisplayFormat) {
        val phoneLanguage = AppNumberFormat.phoneLanguage
        AppNumberFormat.phoneLanguage = { Locale.ITALY }
        try {
            shot { ChooseNumberFormatModal(visible = true, selected = chosen, dismiss = {}, onSelect = {}) }
        } finally {
            AppNumberFormat.phoneLanguage = phoneLanguage
        }
    }

    @Test
    fun `snapshot the lock delay dialog`() = shot {
        ChooseLockDelayModal(visible = true, selected = AppLockDelay.ONE_MINUTE, dismiss = {}, onSelect = {})
    }

    // What the eye hides until some are chosen: every amount, with nothing to say under the switches.
    @Test
    fun `snapshot the dialog of what the eye hides, everything`() = amountsToHideShot(AmountGroup.All)

    // Only balances: percentages and charts that would tell them hide too.
    @Test
    fun `snapshot the dialog of what the eye hides, only balances`() =
        amountsToHideShot(setOf(AmountGroup.BALANCES))

    // Only income, the balances still showing, which tell it as they change.
    @Test
    fun `snapshot the dialog of what the eye hides, only income`() = amountsToHideShot(setOf(AmountGroup.INCOME))

    private fun amountsToHideShot(hidden: Set<AmountGroup>) = shot {
        AmountsToHideModal(visible = true, hidden = hidden, dismiss = {}, onChange = {})
    }

    @Test
    fun `snapshot the corner radius dialog, matching the phone`() = shot {
        ChooseCornerRadiusModal(visible = true, dismiss = {}, onSet = {})
    }

    // Off, the setting the app starts with: the slider at its start, the app drawn solid.
    @Test
    fun `snapshot the glass dialog, off`() = glassShot(level = 0f)

    // Two thirds of the way to clear: the dialog itself in glass, its sheet, its buttons and the
    // slider's value.
    @Test
    fun `snapshot the glass dialog, in glass`() = glassShot(level = 0.66f)

    private fun glassShot(level: Float) {
        AppGlass.level = level
        try {
            shot { ChooseGlassModal(visible = true, dismiss = {}, onSet = {}) }
        } finally {
            AppGlass.level = 0f
        }
    }

    // Nivy's accent chosen, or minimal colors. The wallpaper's is the one Android starts with.
    @Test
    fun `snapshot the colors dialog`() = shot {
        ChooseColorsModal(visible = true, dismiss = {}, onChoosePalette = {}, onChooseMinimal = {})
    }

    // Amber, no longer offered, is still there for who has it, over both columns, in minimal colors too.
    @Test
    fun `snapshot the colors dialog, Amber chosen`() {
        ColorMode.palette = ColorPalette.AMBER
        try {
            shot { ChooseColorsModal(visible = true, dismiss = {}, onChoosePalette = {}, onChooseMinimal = {}) }
        } finally {
            ColorMode.palette = ColorPalette.NIVY
        }
    }

    // Soft, the strength the app starts with: the preview's header and chips in light tints.
    @Test
    fun `snapshot the color strength dialog`() = shot {
        ChooseColorStrengthModal(visible = true, dismiss = {}, onSet = {})
    }

    // Full: the preview's header and chips in the colors themselves, their text still readable.
    @Test
    fun `snapshot the color strength dialog at full`() {
        ColorMode.strength = ColorStrength.FULL
        try {
            shot { ChooseColorStrengthModal(visible = true, dismiss = {}, onSet = {}) }
        } finally {
            ColorMode.strength = ColorStrength.SOFT
        }
    }

    // Pill-shaped, the style the app starts with, chosen: each style with Home's bar drawn in it.
    @Test
    fun `snapshot the bottom bar dialog`() = shot {
        ChooseBottomBarStyleModal(visible = true, dismiss = {}, onChoose = {})
    }

    // Classic chosen: the choice marked on the other style.
    @Test
    fun `snapshot the bottom bar dialog, classic chosen`() {
        AppBottomBar.style = BottomBarStyle.CLASSIC
        try {
            shot { ChooseBottomBarStyleModal(visible = true, dismiss = {}, onChoose = {}) }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
    }

    // Before a key is added: the field's hint, and what becomes of the key, in grey.
    @Test
    fun `snapshot the OpenRouter key dialog`() = shot {
        InsightsKeyModal(visible = true, keyAdded = false, dismiss = {}, onSave = {}, onRemove = {})
    }

    // A key kept, never shown: the field empty again, and Remove key under the lines.
    @Test
    fun `snapshot the OpenRouter key dialog, a key added`() = shot {
        InsightsKeyModal(visible = true, keyAdded = true, dismiss = {}, onSave = {}, onRemove = {})
    }

    // The default model's whole id, to change.
    @Test
    fun `snapshot the model dialog`() = shot {
        InsightsModelModal(visible = true, model = InsightsSettings.DefaultModel, dismiss = {}, onSave = {})
    }

    // Months from the 25th: the wheel with two days each side of it.
    @Test
    fun `snapshot the start day of the month dialog`() = startDayShot(25)

    // The 1st, the wheel's top end: nothing above it, calendar months.
    @Test
    fun `snapshot the start day of the month dialog on the 1st`() = startDayShot(1)

    // The 31st, the wheel's bottom end: nothing under it, a shorter month starting on its last day.
    @Test
    fun `snapshot the start day of the month dialog on the 31st`() = startDayShot(31)

    private fun startDayShot(day: Int) = shot {
        ChooseStartDateOfMonthModal(
            visible = true,
            selectedStartDateOfMonth = day,
            line = { startDayOfMonthLine(it) },
            dismiss = {},
            onStartDateOfMonthSelected = {},
        )
    }

    // The date format dialog shows today's date: on a stopped clock, one that stays the same.
    private fun shot(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val dark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                content()
            }
        }
}

/** November 7, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
