package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a finger still does on a dialog that's closing, as it fades out. */
class ModalClosingTest : FingerTest() {
    private var open by mutableStateOf(true)
    private var added = 0

    @Test
    fun `a second tap on Add, as the dialog closes, adds nothing more`() {
        // when
        touches({ AddDialog() }) {
            touch(listOf(add()))
            touch(listOf(add()))
        }

        // then
        added shouldBe 1
    }

    @Composable
    private fun AddDialog() = NivyPreview {
        Box(Modifier.fillMaxSize()) {
            NivyModal(
                id = null,
                visible = open,
                dismiss = { open = false },
                primaryAction = {
                    ModalAdd {
                        added++
                        open = false
                    }
                },
            ) {}
        }
    }

    private fun add() = part("modal_add").center
}
