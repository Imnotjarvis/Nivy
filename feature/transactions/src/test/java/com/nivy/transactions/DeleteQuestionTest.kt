package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.design.system.colors.GreenDark
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What an account's or a category's page asks before deleting it. */
class DeleteQuestionTest : PageTapTest() {
    private val sent = mutableListOf<TransactionsEvent>()
    private val deleted =
        listOf(TransactionsEvent.Delete(TransactionsScreen()), TransactionsEvent.OnDeleteModalVisible(false))
    private val lock = TestLock()
    private val bank = PageSample.State.copy(
        content = PageSample.Content.copy(account = previewAccount("Bank", GreenDark)),
    )

    @Test
    fun `it says which budgets are deleted too, the ones of that category alone`() {
        // when
        ask(
            PageSample.State.copy(
                content = PageSample.Content.copy(account = null, category = previewCategory("Pets")),
                budgetsDeletedToo = persistentListOf("Pets", "Vet"),
            )
        )

        // then
        words shouldContain "Delete Pets?"
        words shouldContain """
            Its transactions, planned payments and quick adds stay, without a category. This can't be undone.

            The budget "Pets" counts nothing else, so it's deleted too.

            The budget "Vet" counts nothing else, so it's deleted too.
        """.trimIndent()
    }

    @Test
    fun `without such budgets, it's the question alone`() {
        // when
        ask(bank)

        // then
        words shouldContain "Delete Bank?"
        words shouldContain "Its transactions, planned payments, quick adds and credit cards are deleted too. Past " +
            "transfers with your other accounts stay there, as expenses and income. This can't be undone."
    }

    @Test
    fun `its button says Continue, not Delete, and only asks for the name`() {
        // when
        ask(
            bank,
            {
                words shouldNotContain "Delete"
                tap("Continue")()
            },
        )

        // then
        words shouldContain "Type \"Bank\" to delete your account"
        sent shouldBe emptyList()
    }

    @Test
    fun `it's deleted once its exact name is typed, and once however often Delete is tapped`() {
        // when
        ask(
            bank,
            tap("Continue"),
            type("Ban", field = 0),
            tap("Delete"),
            { sent shouldBe emptyList() },
            type("Bank", field = 0),
            tap("Delete"),
            tap("Delete"),
        )

        // then
        sent shouldBe deleted
    }

    @Test
    fun `a name typed as the app locks is still there once it's unlocked, and is enough to delete`() {
        // when
        ask(
            bank,
            tap("Continue"),
            type("Bank", field = 0),
            *lock.steps,
            {
                words shouldContainAll listOf("Type \"Bank\" to delete your account", "Bank")
                tap("Delete")()
            },
        )

        // then
        sent shouldBe deleted
    }

    private fun ask(state: TransactionsState, vararg steps: () -> Unit = arrayOf({})) = tapThrough(*steps) {
        lock.Under {
            NivyPreview {
                BoxWithConstraints {
                    DeleteModals(TransactionsScreen(), state.copy(deleteModalVisible = true), onEvent = { sent += it })
                }
            }
        }
    }
}
