package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The payments added from notifications, in light and dark, in both color modes: the page before any app
 * is chosen, the apps to choose and the sheet with all the phone's, how it's going in each way it can,
 * and the last 30 days. In a phone's window, at 2 pixels a dp.
 */
@RunWith(TestParameterInjector::class)
class PaymentsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot before any app is chosen`() = setUp(PaymentsPage.FirstTime)

    @Test
    fun `snapshot the apps to choose`() = apps(PaymentsSample.Apps)

    @Test
    fun `snapshot the apps to choose, none chosen`() = apps(PaymentsSample.Apps.copy(chosen = persistentSetOf()))

    @Test
    fun `snapshot all the phone's apps`() = page {
        PhoneAppsSheet(
            visible = true,
            apps = PaymentsSample.Apps.all,
            chosen = PaymentsSample.Apps.chosen,
            dismiss = {},
            onChoose = {},
        )
    }

    @Test
    fun `snapshot it listening`() = setUp(PaymentsSample.On)

    @Test
    fun `snapshot it just turned on`() =
        setUp(PaymentsSample.On.copy(listening = null, heardAt = null, added = 0, notAdded = 0))

    @Test
    fun `snapshot it stopped`() = setUp(PaymentsSample.Stopped)

    @Test
    fun `snapshot it without Android's access`() = setUp(PaymentsSample.NoAccess)

    @Test
    fun `snapshot it off, with Android's access left`() = setUp(PaymentsSample.On.copy(on = false, listening = false))

    @Test
    fun `snapshot the last 30 days`() = lastDays(PaymentsSample.LastDays)

    @Test
    fun `snapshot the last 30 days without a payment`() = lastDays(CaughtPage(persistentListOf(), persistentListOf()))

    private fun setUp(state: PaymentsPage) = page { PaymentNotificationsUI(PaymentNotificationsState(state)) {} }

    private fun apps(state: AppsPage) = page { PaymentAppsUI(PaymentAppsState(state)) {} }

    private fun lastDays(state: CaughtPage) = page { PaymentsCaughtUI(PaymentsCaughtState(state)) {} }

    private fun page(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(theme, minimal = colors == Colors.Minimal) {
            PhoneWindow {
                NivyPreview(
                    theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                    timeProvider = PaymentsSample.Now,
                    content = content,
                )
            }
        }
    }
}
