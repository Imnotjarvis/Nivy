package com.nivy.budgets.page

import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.ui.previewCategory
import org.junit.Test

/**
 * A budget's page on a phone 360 dp wide, as many are, in large text, with a long name and amounts in the
 * thousands: names wrap and figures keep their line, and nothing is cut. Drawn at twice the size of a dp.
 */
class OneBudgetNarrowPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    @Test
    fun `snapshot a long name and large amounts, in large text on a narrow phone`() {
        // given
        val renovation = previewCategory("Kitchen and bathroom renovation", Palette.Orange, "house")
        val garden = previewCategory("Garden", Palette.Green, "trees")
        val budget = foodBudget(amount = 12_500.0, name = "House, garden and everything in them")
            .copy(categories = listOf(renovation.id, garden.id))
        val state = loadedPage(
            transactions = listOf(
                spent("2026-07-08", 9_388.5, renovation),
                spent("2026-08-14", 14_431.2, renovation),
                spent("2026-09-09", 11_374.0, garden),
                spent("2026-10-16", 12_355.6, renovation),
                spent("2026-11-03", 1_266.0, garden, "Trees"),
                spent("2026-11-12", 11_640.25, renovation, "Oven"),
            ),
            budget = budget,
            categories = listOf(renovation, garden),
        )

        // then
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width = 720, height = 3800).copy(fontScale = 1.5f))
        snapshot(PaparazziTheme.Light) {
            OnNovember12 { UI(state) }
        }
    }
}
