package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.design.system.colors.GreenDark
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What an account's or a category's page asks before deleting it. */
class DeleteQuestionTest : PageTapTest() {
    @Test
    fun `it says which budgets are deleted too, the ones of that category alone`() {
        // when
        ask(
            PageSample.State.copy(
                account = null,
                category = previewCategory("Pets"),
                budgetsDeletedToo = persistentListOf("Pets", "Vet"),
            )
        )

        // then
        words shouldContain """
            Note: Deleting this category will remove it permanently.

            The budget "Pets" counts nothing else, so it's deleted too.

            The budget "Vet" counts nothing else, so it's deleted too.
        """.trimIndent()
    }

    @Test
    fun `without such budgets, it's the question alone`() {
        // when
        ask(PageSample.State.copy(account = previewAccount("Bank", GreenDark)))

        // then
        words shouldContain "Note: Deleting this account will permanently remove all related transactions."
    }

    private fun ask(state: TransactionsState) = tapThrough({}) {
        NivyPreview {
            BoxWithConstraints {
                DeleteModals(TransactionsScreen(), state.copy(deleteModal1Visible = true), onEvent = {})
            }
        }
    }
}
