package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import org.junit.Rule
import org.junit.Test

/**
 * A dialog has its close button, next to its main action, and a wait has none: there's nothing to
 * cancel, and it closes itself once what it waits for is done. Read from the nodes laid out, by the
 * button's tag.
 */
class ModalCloseButtonTest {
    private var root: RootForTest? = null
    private var nodes: List<SemanticsNode> = emptyList()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        nodes = root?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = false).orEmpty()
    }

    @Test
    fun `a dialog has a close button`() {
        // when
        draw {
            NivyModal(id = null, visible = true, dismiss = {}, primaryAction = { ModalSave {} }) {
                Text(modifier = Modifier.padding(24.dp), text = DialogTitle)
            }
        }

        // then
        texts() shouldContain DialogTitle
        tags() shouldContain CloseButton
    }

    @Test
    fun `a wait has none`() {
        // when
        draw { ProgressModal(title = WaitTitle, description = WaitText, visible = true) }

        // then
        texts() shouldContain WaitTitle
        tags() shouldNotContain CloseButton
    }

    private fun draw(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                content()
            }
        }

    private fun tags(): List<String> = nodes.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }

    private fun texts(): List<String> =
        nodes.flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
}

// The close button's tag, and what the dialog and the wait say.
private const val CloseButton = "modal_close_button"
private const val DialogTitle = "Edit loan"
private const val WaitTitle = "Recalculating payments"
private const val WaitText = "Converting each payment at today's rate"
