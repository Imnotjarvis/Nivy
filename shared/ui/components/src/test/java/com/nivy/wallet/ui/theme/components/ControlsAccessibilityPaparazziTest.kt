package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.accessibility.AccessibilityRenderExtension
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import org.junit.Before
import org.junit.Rule
import org.junit.Test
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
                    }
                }
                BottomBarFab(backgroundColor = Nivy, contentDescription = "Add transaction") {}
            }
        }
    }

    // On the island, the selected tab's name is drawn and read once; the other tab's, not drawn,
    // is read as its icon's description. Loans' tabs, named, are read by their names.
    @Test
    fun `snapshot the island's tabs and +`() {
        AppBottomBar.style = BottomBarStyle.ISLAND
        try {
            paparazzi.snapshot {
                NivyPreview {
                    Column(Modifier.padding(top = 48.dp)) {
                        BoxWithConstraints(Modifier.fillMaxWidth().height(IslandHeight)) {
                            TabsBottomBar(
                                tabs = {
                                    Tab(R.drawable.ic_home, "Home", selected = true)
                                    Tab(R.drawable.ic_accounts, "Accounts", selected = false)
                                },
                            )
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth().height(IslandHeight)) {
                            TabsBottomBar(
                                tabs = {
                                    BottomBarTab(R.drawable.ic_custom_loan_s, "Pending", true, Nivy) {}
                                    BottomBarTab(R.drawable.ic_custom_loan_s, "Completed", false, Nivy) {}
                                },
                            )
                        }
                    }
                    BottomBarFab(backgroundColor = Nivy, contentDescription = "Add transaction") {}
                }
            }
        } finally {
            AppBottomBar.style = BottomBarStyle.PILL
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
            showName = false,
        ) {}
}

// The island, 80 dp, and its 8 dp margin under it.
private val IslandHeight = 88.dp
