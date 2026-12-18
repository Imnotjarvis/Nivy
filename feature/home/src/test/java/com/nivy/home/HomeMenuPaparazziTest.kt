package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.MainScreenState
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * Home's header and its quick access, the whole screen with the month's cash flow, as
 * HomePaparazziTest has it: the menu open, without Insights and with it; the list at its top, the
 * menu closed; the list scrolled, the header gone; on a phone 360 dp wide, the menu closed and
 * open; and the menu open right to left. In light, dark and light minimal colors where the colors
 * matter, otherwise light.
 */
@RunWith(TestParameterInjector::class)
class HomeMenuPaparazziTest : PaparazziScreenshotTest() {
    // Light, dark and light minimal: dark minimal tells nothing more here.
    enum class Look(val theme: PaparazziTheme, val minimal: Boolean) {
        Light(PaparazziTheme.Light, minimal = false),
        Dark(PaparazziTheme.Dark, minimal = false),
        LightMinimal(PaparazziTheme.Light, minimal = true),
    }

    enum class Menu { Closed, Open }

    @Test
    fun `snapshot Home with its menu open`(@TestParameter look: Look) =
        home(look, menuOpen = true)

    // Once an OpenRouter key has been added: Insights last.
    @Test
    fun `snapshot Home with its menu open, Insights in it`(@TestParameter look: Look) =
        home(look, menuOpen = true, insights = true)

    @Test
    fun `snapshot Home at the list's top, its menu closed`(@TestParameter look: Look) =
        home(look, menuOpen = false)

    @Test
    fun `snapshot Home with its header collapsed`() =
        home(Look.Light, menuOpen = false, atTop = false)

    @Test
    fun `snapshot Home on a phone 360 dp wide`(@TestParameter menu: Menu) {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        home(Look.Light, menuOpen = menu == Menu.Open)
    }

    // The button at the right, the menu grown out of its top right corner.
    @Test
    fun `snapshot Home with its menu open, right to left`() =
        home(Look.Light, menuOpen = true, direction = LayoutDirection.Rtl)

    @OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
    private fun home(
        look: Look,
        menuOpen: Boolean,
        atTop: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        insights: Boolean = false,
    ) {
        snapshot(look.theme, minimal = look.minimal) {
            NivyPreview(if (look.theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                // Whether the menu is open is the main screen's to keep, so Home opens with it open.
                val mainScreen = remember { MainScreenState().apply { homeMenuExpanded = menuOpen } }
                CompositionLocalProvider(
                    LocalMainScreenState provides mainScreen,
                    LocalLayoutDirection provides direction,
                ) {
                    // A box of its own, laid out in [direction] too: the menu's panel takes its
                    // corner from the box Home draws it in.
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        HomeUi(
                            uiState = if (atTop) {
                                SampleHomeState.copy(stats = CashFlow, insights = insights)
                            } else {
                                ScrollableHome
                            },
                            onEvent = {},
                            listState = rememberLazyListState(initialFirstVisibleItemIndex = if (atTop) 0 else 1),
                        )
                    }
                }
            }
        }
    }

    private companion object {
        // HomePaparazziTest's: the month's cash flow.
        val CashFlow = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("400"))

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
