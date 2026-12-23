package com.nivy.wallet.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import org.junit.Test

/** A note of two lines in each of the app's text sizes, every character in it as it was typed. */
class TextStylesPaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a note typed with arrows and dashes in every size`() = snapshot(PaparazziTheme.Light) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            with(MaterialTheme.typography) {
                listOf(headlineLarge, headlineMedium, headlineSmall, titleLarge, bodyLarge, bodyMedium, bodySmall)
            }.forEach { style ->
                Text(
                    text = "Rome -> Milan -- 2 seats\n!= the 5:30 one, >= 40...",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = style,
                )
            }
        }
    }
}
