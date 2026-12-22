package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.accessibility.AccessibilityRenderExtension
import com.nivy.base.model.IntervalType
import com.nivy.design.system.colors.Nivy
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * What TalkBack reads on the shared controls: each one's label, role and state, beside it. The amount
 * keypad reads its layout setting from Hilt, which screenshot tests don't have, so it isn't here.
 */
class ControlsAccessibilityPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        renderExtensions = setOf(AccessibilityRenderExtension()),
        maxPercentDifference = 0.005,
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot the tabs, the + button and a two-option switch`() {
        paparazzi.snapshot {
            NivyPreview {
                Column(Modifier.padding(top = 48.dp)) {
                    SegmentedTrack(
                        labels = listOf("Borrow", "Lend"),
                        selected = 0,
                        modifier = Modifier.padding(16.dp),
                    ) {}
                    BoxWithConstraints(Modifier.fillMaxWidth().height(96.dp)) {
                        TabsBottomBar(
                            tabs = {
                                Tab(R.drawable.ic_home, "Home", selected = true)
                                Tab(R.drawable.ic_accounts, "Accounts", selected = false)
                            },
                        )
                        BottomBarFab(backgroundColor = Nivy, contentDescription = "Add transaction") {}
                    }
                }
            }
        }
    }

    // Twelve months on a phone 360 dp wide, written short and read whole, May picked and those after June
    // not to pick; how often, in weeks; a choice of words, one of a kind and one beside others; and a
    // slider, which reads its words rather than how far along its track it is.
    @Test
    fun `snapshot a month, how often, chips and a slider to set`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260))
        paparazzi.snapshot {
            NivyPreview {
                Column(Modifier.padding(top = 48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MonthPicker(
                        year = 2026,
                        picked = YearMonth.of(2026, 5),
                        onYear = {},
                        onPick = {},
                        years = 2025..2026,
                        canPick = { it <= YearMonth.of(2026, 6) },
                    )
                    IntervalPicker(
                        intervalN = 2,
                        intervalType = IntervalType.WEEK,
                        onSetIntervalN = {},
                        label = { SectionTitle("Repeats every") },
                    ) {}
                    ChoiceChip(text = "All time", chosen = true, modifier = Modifier.padding(start = 24.dp)) {}
                    ChoiceChip(
                        text = "#Holiday",
                        chosen = false,
                        modifier = Modifier.padding(start = 24.dp),
                        role = Role.Checkbox,
                    ) {}
                    NivySlider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        name = "Color strength",
                        state = "Soft",
                        position = 0f,
                        range = 0f..1f,
                        least = "Soft",
                        most = "Full",
                        onPosition = {},
                    )
                }
            }
        }
    }

    // As the main screen's bar draws them: icons only, which TalkBack reads by name.
    @Composable
    private fun RowScope.Tab(@DrawableRes icon: Int, name: String, selected: Boolean) =
        BottomBarTab(
            icon = icon,
            name = name,
            selected = selected,
            selectedColor = Nivy,
        ) {}
}
