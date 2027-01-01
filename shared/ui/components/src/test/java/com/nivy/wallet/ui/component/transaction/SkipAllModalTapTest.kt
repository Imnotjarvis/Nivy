package com.nivy.wallet.ui.component.transaction

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What Skip all asks as the payments it's about change under it. */
class SkipAllModalTapTest : PageTapTest() {
    // It closes by itself a moment after the last payment is gone.
    override val stepFrames = 10

    private val bank = previewAccount("Bank", color = Palette.Blue)
    private val rent = previewTransaction(TransactionType.EXPENSE, bank, amount = 650.0, settled = false)

    private var open by mutableStateOf(true)
    private var overdue: ImmutableList<Transaction> by mutableStateOf(persistentListOf(rent))
    private val skipped = mutableListOf<List<Transaction>>()

    @Test
    fun `with none left to skip it closes as it was, and stays closed as one comes back with Undo`() {
        // when
        ask(
            { words shouldContain "Are you sure you want to skip the overdue payment listed?" },
            { overdue = persistentListOf() },
            {
                words shouldNotContain "Confirm skipping all"
                overdue = persistentListOf(rent)
            },
        )

        // then
        open shouldBe false
        words shouldNotContain "Confirm skipping all"
        read.flatten().filter { it.startsWith("Are you sure") }.distinct() shouldBe
            listOf("Are you sure you want to skip the overdue payment listed?")
        skipped shouldBe emptyList()
    }

    private fun ask(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            SkipAllModal(visible = open, overdue = overdue, dismiss = { open = false }, onSkip = { skipped += it })
        }
    }
}
