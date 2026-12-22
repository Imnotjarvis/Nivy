package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** The settings' dialogs stay as they were left while they fade out, and start anew the next time they open. */
class SettingsDialogsTapTest : PageTapTest() {
    private var open by mutableStateOf(true)
    private var keyAdded by mutableStateOf(false)
    private val saved = mutableListOf<String>()

    private val close = { open = false }
    private val openAgain = { open = true }

    @After
    fun putSettingBack() {
        AppCornerRadius.setting = null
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
