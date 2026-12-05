package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.releaseComposeMainDispatcher
import com.nivy.wallet.NivyPreview
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * The settings' option dialogs, each with an option chosen: in light and dark, in both color modes.
 * Each as it stands once it's open, whatever test ran before: a dialog makes room for its row of
 * buttons once that row is measured, so it composes twice, and a picture taken before the second
 * time has the dialog's last lines under the buttons. Without the system bars, which would be
 * drawn over that row.
 */
@RunWith(TestParameterInjector::class)
class SettingsDialogsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Colors { Default, Minimal }

    @Before
    fun letComposeRun() = releaseComposeMainDispatcher()

    @Test
    fun `snapshot the date format dialog`() = shot {
        ChooseDateFormatModal(visible = true, selected = DateDisplayFormat.entries.first(), dismiss = {}, onSelect = {})
    }

    @Test
    fun `snapshot the lock delay dialog`() = shot {
        ChooseLockDelayModal(visible = true, selected = AppLockDelay.ONE_MINUTE, dismiss = {}, onSelect = {})
    }

    @Test
    fun `snapshot the corner radius dialog, matching the phone`() = shot {
        ChooseCornerRadiusModal(visible = true, dismiss = {}, onSet = {})
    }

    // Nivy's palette chosen, or minimal colors.
    @Test
    fun `snapshot the colors dialog`() = shot {
        ChooseColorsModal(visible = true, dismiss = {}, onChoosePalette = {}, onChooseMinimal = {})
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

    // The island chosen: the last of the three.
    @Test
    fun `snapshot the bottom bar dialog, the island chosen`() {
        AppBottomBar.style = BottomBarStyle.ISLAND
        try {
            shot { ChooseBottomBarStyleModal(visible = true, dismiss = {}, onChoose = {}) }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
        }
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
