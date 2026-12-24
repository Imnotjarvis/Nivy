package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/** The settings' dialogs stay as they were left while they fade out, and start anew the next time they open. */
class SettingsDialogsTapTest : PageTapTest() {
    private var open by mutableStateOf(true)
    private var keyAdded by mutableStateOf(false)
    private val saved = mutableListOf<String>()

    private val close = { open = false }
    private val openAgain = { open = true }
    private val phoneLanguage = AppNumberFormat.phoneLanguage

    @After
    fun putSettingBack() {
        AppCornerRadius.setting = null
        ColorMode.palette = ColorPalette.NIVY
        AppNumberFormat.phoneLanguage = phoneLanguage
    }

    @Test
    fun `the key pasted stays hidden in its field until the sheet's gone, and isn't there the next time`() {
        // when
        on({ KeySheet() }, type("sk-or-1", field = 0), tap("Save"), openAgain)

        // then
        saved shouldBe listOf("sk-or-1")
        val closing = lastOf("OpenRouter key")
        closing shouldContain HiddenKey
        closing shouldNotContain RemoveKey
        words shouldContain RemoveKey
        words shouldNotContain HiddenKey
    }

    @Test
    fun `a model closed with × stays as typed until the sheet's gone, and opens again on the one asked`() {
        // when
        on({ ModelSheet() }, type("another/model", field = 0), closeSheet(), openAgain)

        // then
        lastOf("Model") shouldContain "another/model"
        words shouldContain "the/model"
    }

    @Test
    fun `a corner radius closed with × stays as picked until the dialog's gone, and opens again on the one set`() {
        // given
        AppCornerRadius.setting = 0.dp

        // when
        on({ RadiusDialog() }, tap("Like my phone"), closeSheet(), openAgain)

        // then
        lastOf("Corner radius") shouldContain "Round"
        words shouldNotContain "Round"
    }

    @Test
    fun `a color chosen is sent and closes the dialog, Minimal as an accent does`() {
        // when
        on({ ColorsDialog() }, tap("Pink"), openAgain, tap("Minimal"))

        // then
        saved shouldBe listOf("PINK", "minimal colors")
        words shouldNotContain "Minimal"
    }

    @Test
    fun `Amber is only offered to who has it`() {
        on({ ColorsDialog() })
        words shouldNotContain "Amber"

        ColorMode.palette = ColorPalette.AMBER
        on({ ColorsDialog() })
        words shouldContain "Amber"
    }

    @Test
    fun `another color chosen, Amber stays until the dialog's gone`() {
        // given
        ColorMode.palette = ColorPalette.AMBER

        // when
        on({ ColorsDialog() }, tap("Pink"), openAgain)

        // then
        lastOf("Colors") shouldContain "Amber"
        words shouldNotContain "Amber"
    }

    @Test
    fun `a number format chosen is sent and closes the sheet`() {
        // when
        on({ NumberFormatSheet() }, tap("1.234,56"), openAgain, tap("1,234.56"), openAgain, tap("Like my phone"))

        // then
        saved shouldBe listOf("COMMA", "POINT", "PHONE")
        words shouldNotContain "Number format"
    }

    @Test
    fun `the phone's number format has an example, as the phone's own language writes it`() {
        // given: the app is in English, as on any phone that lists it
        val written = listOf("en-US" to "1,234.56", "it-IT" to "1.234,56", "de-CH" to "1’234.56")

        for ((language, example) in written) {
            AppNumberFormat.phoneLanguage = { Locale.forLanguageTag(language) }

            // when
            on({ NumberFormatSheet() })

            // then
            withClue(language) {
                words shouldContainInOrder listOf("Like my phone", example, "1.234,56", "1,234.56")
            }
        }
    }

    @Composable
    private fun BoxWithConstraintsScope.NumberFormatSheet() = ChooseNumberFormatModal(
        visible = open,
        selected = NumberDisplayFormat.PHONE,
        dismiss = close,
        onSelect = { saved += it.name },
    )

    @Composable
    private fun BoxWithConstraintsScope.KeySheet() = InsightsKeyModal(
        visible = open,
        keyAdded = keyAdded,
        dismiss = close,
        onSave = {
            saved += it
            keyAdded = true
        },
        onRemove = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.ModelSheet() =
        InsightsModelModal(visible = open, model = "the/model", dismiss = close, onSave = {})

    @Composable
    private fun BoxWithConstraintsScope.ColorsDialog() = ChooseColorsModal(
        visible = open,
        dismiss = close,
        onChoosePalette = {
            saved += it.name
            ColorMode.palette = it
        },
        onChooseMinimal = { saved += "minimal colors" },
    )

    @Composable
    private fun BoxWithConstraintsScope.RadiusDialog() =
        ChooseCornerRadiusModal(visible = open, dismiss = close, onSet = {})

    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) { NivyPreview(content = dialog) }

    private companion object {
        const val RemoveKey = "Remove key"

        /** "sk-or-1", a dot for each character. */
        const val HiddenKey = "•••••••"
    }
}
