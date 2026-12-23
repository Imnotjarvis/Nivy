package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** A dialog keeps what's typed or picked in it until it's gone, and starts anew the next time it opens. */
class DialogsClosingTapTest : PageTapTest() {
    private var open by mutableStateOf(true)
    private var amount by mutableDoubleStateOf(50.0)
    private var description by mutableStateOf<String?>(null)
    private var title by mutableStateOf("Currency")
    private var savedCurrency: String? = null

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()

    private val close = { open = false }
    private val openAgain = { open = true }
    private val look = { seen = words }

    @Test
    fun `the category picker keeps what its search found, and opens again on every category`() {
        // when
        on({ CategoryPicker() }, type("gro", field = 0), tap("Groceries"), openAgain)

        // then
        val closing = lastOf("Choose category")
        closing shouldContainAll listOf("gro", "Groceries")
        closing shouldNotContain "Bills"
        words shouldContainAll listOf("Bills", "Groceries")
        words shouldNotContain "gro"
    }

    @Test
    fun `the amount pad keeps the digits entered, and opens again on the amount they came to`() {
        // when
        on({ AmountPad() }, tap("1"), tap("2"), tap("Enter"), openAgain)

        // then
        lastOf("Enter") shouldContain "12"
        words shouldContain "12.00"
    }

    @Test
    fun `the amount pad closed with × opens again on the amount set, which the first digit replaces`() {
        // when
        on({ AmountPad() }, tap("7"), tap("7"), closeSheet(), openAgain, look, tap("3"), tap("3"))

        // then
        lastOf("Enter") shouldContain "77"
        seen shouldContain "50.00"
        words shouldContain "33"
    }

    @Test
    fun `the amount pad starts again on another amount while it's open`() {
        // when
        on({ AmountPad() }, tap("7"), tap("7"), { amount = 20.0 }, look, tap("3"), tap("3"))

        // then
        seen shouldContain "20.00"
        words shouldContain "33"
    }

    @Test
    fun `the calculator keeps its sum, and the amount pad gets the result`() {
        // when
        on({ AmountPad() }, tapNamed("Calculator"), tap("+"), tap("2"), tap("Done"))

        // then
        lastOf("Calculator") shouldContain "50.00+2"
        words shouldContain "52.00"
    }

    @Test
    fun `a description keeps its button as it's added, and its words as it's deleted`() {
        // when
        on({ Description() }, type("Rent", field = 0), tap("Add"), openAgain, tapNamed("Delete"))

        // then
        lastOf("Description") shouldContainAll listOf("Rent", "Add")
        val deleting = read.last { "Description" in it }
        deleting shouldContain "Rent"
        deleting shouldNotContain "Add"
    }

    @Test
    fun `a description closed with × opens again as it was saved`() {
        // given
        description = "Rent"

        // when
        on({ Description() }, type("Rent and bills", field = 0), closeSheet(), openAgain)

        // then
        lastOf("Description") shouldContain "Rent and bills"
        words shouldContain "Rent"
    }

    @Test
    fun `the dialog that asks for a name to delete opens again without it`() {
        // when
        on({ DeleteByName() }, type("Bank", field = 0), closeSheet(), openAgain)

        // then
        lastOf("Confirm deletion") shouldContain "Bank"
        words shouldNotContain "Bank"
    }

    @Test
    fun `the currency picked is the one saved, though the dialog's page changes meanwhile`() {
        // when
        on({ Currency() }, type("us dollar", field = 0), tap("USD"), { title = "Set currency" }, tap("Save"))

        // then
        savedCurrency shouldBe "USD"
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun BoxWithConstraintsScope.CategoryPicker() = ChooseCategoryModal(
        visible = open,
        initialCategory = null,
        categories = listOf(previewCategory("Bills"), previewCategory("Groceries")),
        mostUsed = emptyList(),
        showCategoryModal = {},
        onCategoryChanged = {},
        dismiss = close,
    )

    @Composable
    private fun BoxWithConstraintsScope.AmountPad() = AmountModal(
        // As the pages give it: another for each amount.
        id = remember(amount) { UUID.randomUUID() },
        visible = open,
        currency = "EUR",
        initialAmount = amount,
        dismiss = close,
    ) { amount = it }

    @Composable
    private fun BoxWithConstraintsScope.Description() = DescriptionModal(
        visible = open,
        description = description,
        onDescriptionChanged = { description = it },
        dismiss = close,
    )

    @Composable
    private fun BoxWithConstraintsScope.DeleteByName() = DeleteConfirmationModal(
        title = "Confirm deletion",
        description = "Type the account's name to delete it",
        visible = open,
        enableDeletionButton = true,
        onAccountNameChange = {},
        dismiss = close,
    ) {}

    @Composable
    private fun BoxWithConstraintsScope.Currency() = CurrencyModal(
        title = title,
        initialCurrency = NivyCurrency.fromCode("EUR"),
        visible = open,
        dismiss = close,
    ) { savedCurrency = it }

    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) {
            NivyPreview {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) { dialog() }
            }
        }
}
