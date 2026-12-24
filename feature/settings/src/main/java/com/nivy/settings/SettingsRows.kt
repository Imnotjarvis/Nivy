package com.nivy.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.wallet.ui.theme.components.SectionTitle

/**
 * A section's title, on the page above its panel, as a day's date is over its rows: 24 dp under the
 * panel before, or the page's title, at the page text's edge, its panel 12 dp under it.
 */
@Composable
internal fun SettingsSectionTitle(text: String) {
    Spacer(Modifier.height(24.dp))
    SectionTitle(text = text, modifier = Modifier.padding(horizontal = 24.dp))
    Spacer(Modifier.height(12.dp))
}
