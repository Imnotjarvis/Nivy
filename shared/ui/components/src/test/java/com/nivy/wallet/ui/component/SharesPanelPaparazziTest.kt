package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What a total splits into: with one part picked of nine, two beside each other of the same color; and where
 * the panel has less to say, two parts as large as each other over one too small to see, with a note but
 * no finding, and a part alone, with neither.
 */
@RunWith(TestParameterInjector::class)
class SharesPanelPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot two parts alike, and one alone`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Panel(
                        "Groceries" to 450.0,
                        "Eating out" to 450.0,
                        "Gifts" to 0.40,
                        note = "86.00 EUR more than in October",
                    )
                    Spacer(Modifier.height(16.dp))
                    Panel("Groceries" to 450.0)
                }
            }
        }
    }

    @Test
    fun `snapshot one part picked of nine`() {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Panel(
                    "Rent" to 720.0,
                    "Groceries" to 520.0,
                    "Eating out" to 380.0,
                    "Transport" to 230.0,
                    "Bills" to 120.0,
                    "Health" to 90.0,
                    "Gifts" to 80.0,
                    "Sport" to 45.0,
                    "Books" to 20.0,
                    picked = "Eating out",
                    note = "86.00 EUR more than in October",
                )
            }
        }
    }

    @Composable
    private fun Panel(vararg parts: Pair<String, Double>, picked: String? = null, note: String? = null) = SharesPanel(
        title = "Where it went",
        legend = pluralStringResource(R.plurals.report_scope_categories, parts.size, parts.size),
        parts = parts.mapIndexed { index, (name, amount) ->
            val category = previewCategory(name, PartColors[index % PartColors.size])
            SharePart(category.id.value, name, categoryColor(category), amount)
        }.toImmutableList(),
        total = parts.sumOf { it.second },
        currency = "EUR",
        most = R.string.shares_took_the_most,
        note = note,
        picked = picked?.let { PickedPart(previewCategory(it).id.value) },
        onPick = {},
        onOpen = {},
    )

    private companion object {
        val PartColors = listOf(Palette.Orange, Palette.Red, Palette.Blue, Palette.Green, Palette.Green)
    }
}
