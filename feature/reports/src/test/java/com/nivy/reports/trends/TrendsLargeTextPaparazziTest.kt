package com.nivy.reports.trends

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PanelsFrame
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Test
import java.util.UUID

/**
 * In larger text on a narrow phone, each whole and none touching another: the accounts' names under their
 * chart, three to a row at most; the amounts under the months ahead; and the parts of the day over the
 * weekdays' dots.
 */
class TrendsLargeTextPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    @Test
    fun `snapshot the names and the amounts along the charts in larger text`() {
        val detail = TrendsSample.Detail
        val balances = listOf(
            account("Current account", Palette.Blue3) to detail.months.indices.map { 9_000.0 + 150.0 * it },
            account("Credit card", Palette.Orange3) to detail.months.indices.map { 900.0 },
            account("Emergency fund", Palette.Green) to detail.months.indices.map { 4_000.0 + 50.0 * it },
            account("Cash", Palette.Purple1) to detail.months.indices.map { 200.0 },
        )
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = Tall).copy(fontScale = 1.3f))
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = TrendsSample.November9) {
                PanelsFrame(
                    listOf(
                        {
                            AccountsPanel(
                                accountSeries(balances),
                                owed = emptyList(),
                                axis = monthAxis(detail.months.map { it.period }),
                                selected = 7,
                                currency = "EUR",
                                onSelect = {},
                            )
                        },
                        { AheadSample(picked = null) },
                        { WhenPanel(checkNotNull(detail.punchCard), currency = "EUR") },
                    )
                )
            }
        }
    }

    private fun account(name: String, color: Color) = Account(
        id = AccountId(UUID.nameUUIDFromBytes(name.toByteArray())),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(color.toArgb()),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        // 1,352 dp: the three panels, and 16 dp under them.
        const val Tall = 2_704
    }
}
