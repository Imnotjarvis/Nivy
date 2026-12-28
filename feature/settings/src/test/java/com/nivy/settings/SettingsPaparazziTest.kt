package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.backup.WeeklyBackup
import com.nivy.data.insights.InsightsSettings
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/**
 * The Settings screen: its top, the whole page, from the title to the last row, with Lock app on,
 * and the top on a phone 360 dp wide, where the longer names wrap, in light and dark, in both color
 * modes; the Insights section with a key added, between the sections around it; Privacy with only
 * some amounts to hide, on that narrow phone; and Your data with the weekly backup off, on and
 * failing. The page has it on, and some of its other switches on, some off. Drawn at twice the size
 * of a dp on a phone as wide as a Pixel 6 Pro, as the budgets' whole pages are: the whole page is
 * one frame as tall as it, which scaled down to fit would be too small to read.
 */
@RunWith(TestParameterInjector::class)
class SettingsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the top of settings`() = settings(phoneAt2x(), lockApp = false)

    @Test
    fun `snapshot the whole of settings`() = settings(phoneAt2x(height = WholePage), lockApp = true)

    @Test
    fun `snapshot the top of settings on a narrow phone`() = settings(phoneAt2x(width = Narrow), lockApp = false)

    // Between Privacy and Notifications, as on the page, a key added: said to be there, never shown, with what it
    // was charged this month.
    @Test
    fun `snapshot the Insights section, a key added`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 8.dp)
                ) {
                    PrivacySection(
                        state = SampleSettingsState,
                        onEvent = {},
                        onChooseLockDelay = {},
                        onChooseAmountsToHide = {},
                    )
                    InsightsSection(
                        keyAdded = true,
                        model = InsightsSettings.DefaultModel,
                        spent = InsightsSpent.Known(0.12),
                        onChooseKey = {},
                        onChooseModel = {},
                    )
                    NotificationsSection(SampleSettingsState, onEvent = {})
                }
            }
        }
    }

    // Only balances hidden, then all but them, the longest of what the row under Hide amounts can say.
    @Test
    fun `snapshot Privacy with some amounts to hide, on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = Narrow))
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 8.dp)
                ) {
                    listOf(
                        persistentSetOf(AmountGroup.BALANCES),
                        persistentSetOf(AmountGroup.INCOME, AmountGroup.SPENDING),
                    ).forEach { toHide ->
                        PrivacySection(
                            state = SampleSettingsState.copy(hideAmounts = true, amountsToHide = toHide),
                            onEvent = {},
                            onChooseLockDelay = {},
                            onChooseAmountsToHide = {},
                        )
                    }
                }
            }
        }
    }

    // Off, as it starts; on, to a folder in the phone's Documents, with a backup made by hand since; and
    // when its folder can't be reached.
    @Test
    fun `snapshot Your data, without a weekly backup, with one, and one that fails`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = ThreeSections))
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(top = 8.dp)
                    ) {
                        listOf(
                            SampleSettingsState,
                            SampleSettingsState.copy(weeklyBackup = Weekly, lastBackupAt = FixedTime.utcNow()),
                            SampleSettingsState.copy(
                                weeklyBackup = Weekly.copy(failed = true),
                                lastBackupAt = Weekly.savedAt,
                            ),
                        ).forEach { YourDataSection(it, onEvent = {}, onDeleteAllData = {}) }
                    }
                }
            }
        }
    }

    // Settings on [device], its date format's example on a stopped clock.
    private fun settings(device: DeviceConfig, lockApp: Boolean) {
        paparazzi.unsafeUpdateConfig(deviceConfig = device)
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    UI(
                        state = SampleSettingsState.copy(
                            currentTheme = if (dark) Theme.DARK else Theme.LIGHT,
                            lockApp = lockApp,
                            featuresOn = FeaturesOn,
                            weeklyBackup = Weekly,
                            lastBackupAt = Weekly.savedAt,
                        ),
                        onEvent = {},
                    )
                }
            }
        }
    }

    private companion object {
        // 3,406 dp: taller than the whole page.
        const val WholePage = 6_812

        // 1,560 dp: Your data three times over.
        const val ThreeSections = 3_120

        // 360 dp, a small phone's width.
        const val Narrow = 720

        // Of each kind, some on and some off: the total above the accounts, what's left a day on Home
        // and the searches on Categories and of titles on, as they start, and compact accounts and
        // account colors on.
        val FeaturesOn = persistentSetOf(
            SettingFeature.CompactAccounts,
            SettingFeature.AccountColors,
            SettingFeature.TotalAboveAccounts,
            SettingFeature.LeftADayOnHome,
            SettingFeature.CategorySearch,
            SettingFeature.TitleSuggestions,
        )

        // November 7, 2026, noon, in UTC.
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

        // Its last one saved four days before.
        val Weekly = WeeklyBackup(
            folder = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FNivy%20backups",
            folderName = "Documents, Nivy backups",
            savedAt = Instant.parse("2026-11-03T12:00:00Z"),
            files = emptyList(),
        )
    }
}
