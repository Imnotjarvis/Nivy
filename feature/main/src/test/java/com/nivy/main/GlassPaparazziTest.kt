package com.nivy.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.glass.glass
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.nestedShape
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.NivyModal
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The glass look, two thirds of the way to clear, on a page of blocks as the main screen draws
 * one: the page's tone, blocks of frosted glass with a lit rim and what sits on them, colored
 * buttons as tinted glass, and over them what blurs the page: each bar, its add menu, and a
 * dialog. Without the phone's bars, which the test would draw over them.
 */
@RunWith(TestParameterInjector::class)
class GlassPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest(showSystemUi = false) {

    @After
    fun reset() {
        AppGlass.level = 0f
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `snapshot a page under each bar, in glass`(@TestParameter style: BottomBarStyle) = shot(style)

    @Test
    fun `snapshot the add menu over the page, in glass`(@TestParameter style: BottomBarStyle) =
        shot(style, menu = true)

    @Test
    fun `snapshot a dialog over the page and the bar, in glass`() = shot(BottomBarStyle.ISLAND, dialog = true)

    private fun shot(style: BottomBarStyle, menu: Boolean = false, dialog: Boolean = false) {
        AppBottomBar.style = style
        AppGlass.level = GlassLevel
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                // As the main screen draws them: the page, what it opens over itself, then the bar.
                TabPages(MainTab.HOME) { _, content ->
                    Page(content)
                    if (dialog) Dialog()
                }
                SampleBottomBar(expanded = menu)
            }
        }
    }

    // Blocks down the screen and under the bar, each with its lines, an amount of each kind, what
    // sits on a block, and buttons in the app's colors.
    @Composable
    private fun Page(modifier: Modifier = Modifier) {
        Column(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            Text(
                text = "Secondary text on the page",
                modifier = Modifier.padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            repeat(Blocks) { Block(it) }
        }
    }

    @Composable
    private fun Block(index: Int) {
        val colors = MaterialTheme.colorScheme
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glass(colors.surfaceVariant, MaterialTheme.shapes.medium)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Block ${index + 1}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("+1,240.00", color = incomeGreen(colors.surfaceVariant))
                Text("-380.50", color = expenseRed(colors.surfaceVariant))
                Box(Modifier.glass(colors.surface, nestedShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("On a block", color = colors.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val fills = listOf(Nivy, Green, Orange, expenseRed(colors.surface))
                for (fill in fills.drop(index % 2).take(Buttons)) {
                    NivyButton(text = "Button", backgroundColor = fill) {}
                }
            }
        }
    }

    @Composable
    private fun BoxWithConstraintsScope.Dialog() {
        val colors = MaterialTheme.colorScheme
        NivyModal(id = null, visible = true, dismiss = {}, primaryAction = { ModalSave {} }) {
            Spacer(Modifier.height(24.dp))
            Text("A dialog", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Text("Secondary text on the sheet", Modifier.padding(horizontal = 24.dp), color = colors.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .glass(colors.surfaceVariant, MaterialTheme.shapes.medium)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("A block on the sheet")
                Text("Secondary text on it", color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(DialogRoom.dp))
        }
    }

    private companion object {
        const val GlassLevel = 0.66f

        // Enough blocks to run under the bar; three buttons a block; the room under the dialog's block.
        const val Blocks = 6
        const val Buttons = 3
        const val DialogRoom = 120
    }
}
