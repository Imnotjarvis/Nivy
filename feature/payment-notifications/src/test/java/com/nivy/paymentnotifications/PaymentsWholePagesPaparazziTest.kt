package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import com.nivy.domain.notification.PaymentSource
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * The pages of the payments from notifications whole, in light: how it's going, to its last row, once it
 * was tried and with an app whose account is gone; each reason a payment wasn't added for; and all of them
 * on a phone 360 dp wide in text half as large again, where every name and value keeps its room. Drawn at
 * 2 pixels a dp, in frames as tall as the pages.
 */
class PaymentsWholePagesPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    private val accountGone = PaymentsSample.On.copy(
        tryIt = TryIt.Read,
        sources = (PaymentsSample.On.sources + PaymentSource("revolut", "Revolut", card = null, paidFrom = null))
            .toImmutableList(),
    )

    @Test
    fun `snapshot how it's going, tried, an account gone`() = page(phoneAt2x(height = 2_300)) { SetUp(accountGone) {} }

    @Test
    fun `snapshot every reason one wasn't added for`() = page(phoneAt2x(height = 3_700)) {
        PaymentsCaughtUI(PaymentsCaughtState(PaymentsSample.EveryReason)) {}
    }

    // Opened again to change them, on a phone with none of the known ones.
    @Test
    fun `snapshot another app alone, to change`() = page(phoneAt2x(height = 1_100)) {
        PaymentAppsUI(
            PaymentAppsState(AppsPage(persistentListOf(), PaymentsSample.Apps.all, persistentSetOf(), changing = true))
        ) {}
    }

    @Test
    fun `snapshot what it does in large text on a phone 360 dp wide`() = page(narrowLarge(height = 3_300)) {
        PaymentNotificationsUI(PaymentNotificationsState(PaymentsPage.FirstTime)) {}
    }

    @Test
    fun `snapshot the apps to choose in large text on a phone 360 dp wide`() = page(narrowLarge(height = 2_100)) {
        PaymentAppsUI(PaymentAppsState(PaymentsSample.Apps)) {}
    }

    @Test
    fun `snapshot how it's going in large text on a phone 360 dp wide`() = page(narrowLarge(height = 3_960)) {
        SetUp(accountGone.copy(access = false)) {}
    }

    @Test
    fun `snapshot the last 30 days in large text on a phone 360 dp wide`() = page(narrowLarge(height = 3_400)) {
        PaymentsCaughtUI(PaymentsCaughtState(PaymentsSample.LastDays)) {}
    }

    private fun page(phone: DeviceConfig, content: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(PaparazziTheme.Light) {
            PhoneWindow { NivyPreview(timeProvider = PaymentsSample.Now, content = content) }
        }
    }

    private fun narrowLarge(height: Int) = phoneAt2x(width = 720, height = height).copy(fontScale = 1.5f)
}
