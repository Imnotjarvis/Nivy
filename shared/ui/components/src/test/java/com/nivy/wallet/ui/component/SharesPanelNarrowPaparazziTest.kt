package com.nivy.wallet.ui.component

import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.Theme
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.R
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * What a total splits into on a phone 360 dp wide, in large text, where an amount in the millions and its
 * share don't fit a line: the share goes under it, both whole. Drawn at twice the size of a dp.
 */
class SharesPanelNarrowPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = phoneAt2x(width = 720, height = 1800).copy(fontScale = 1.5f),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot amounts in the millions in large text on a narrow phone`() {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                NivyPreview(Theme.LIGHT) {
                    SharesPanel(
                        title = "Where it went",
                        legend = "3 categories",
                        parts = persistentListOf(
                            part("Renovation", 12_500_000.0),
                            part("Gifts", 900_000.0),
                            part("Eating out", 250_000.0),
                        ),
                        total = 13_650_000.0,
                        currency = "IDR",
                        most = R.string.shares_took_the_most,
                        picked = null,
                        onPick = {},
                        onOpen = {},
                    )
                }
            }
        }
    }

    private fun part(name: String, amount: Double) =
        previewCategory(name, Palette.Orange).let { SharePart(it.id.value, name, categoryColor(it), amount) }
}
