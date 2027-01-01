package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.TransactionType
import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.base.model.TransactionType.INCOME
import com.nivy.base.model.TransactionType.TRANSFER
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.theme.components.ChangeTransactionTypeModal
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import com.nivy.wallet.ui.theme.modal.edit.DescriptionModal
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/**
 * A dialog keeps what's typed or picked in it until it's gone, and starts anew the next time it opens;
 * and what the amount pad takes and what it doesn't, which keeps it open.
 */
class DialogsClosingTapTest : PageTapTest() {
    private var open by mutableStateOf(true)
    private var amount by mutableDoubleStateOf(50.0)
    private var currency by mutableStateOf("EUR")
    private var description by mutableStateOf<String?>(null)
    private var title by mutableStateOf("Currency")
    private var savedCurrency: String? = null
    private var type: TransactionType? = null

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()

    private val close = { open = false }
    private val openAgain = { open = true }
    private val look = { seen = words }

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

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
        lastOf("Enter") shouldContain "12 EUR"
        words shouldContain "12.00 EUR"
    }

    @Test
    fun `the amount pad closed with × opens again on the amount set, which the first digit replaces`() {
        // when
        on({ AmountPad() }, tap("7"), tap("7"), closeSheet(), openAgain, look, tap("3"), tap("3"))

        // then
        lastOf("Enter") shouldContain "77 EUR"
        seen shouldContain "50.00 EUR"
        words shouldContain "33 EUR"
    }

    @Test
    fun `the amount pad starts again on another amount while it's open`() {
        // when
        on({ AmountPad() }, tap("7"), tap("7"), { amount = 20.0 }, look, tap("3"), tap("3"))

        // then
        seen shouldContain "20.00 EUR"
        words shouldContain "33 EUR"
    }

    @Test
    fun `the amount pad keeps what's typed as its currency changes, as with the account picked over it`() {
        // when
        on({ AmountPad() }, tap("7"), { currency = "USD" }, tap("+"), tap("5"))

        // then
        words shouldContainAll listOf("7+5", "= 12.00 USD")
    }

    @Test
    fun `the amount pad starts again on another number format, which would read what's typed as another amount`() {
        // given
        val chooseComma = { AppNumberFormat.chosen = NumberDisplayFormat.COMMA }

        // when
        on({ AmountPad() }, *keys("1234.5"), chooseComma, look, tap("Enter"))

        // then
        amount shouldBe 50.0
        open shouldBe false
        seen shouldContain "50,00 EUR"
    }

    @Test
    fun `a sum typed on the amount pad shows what it comes to, which Enter takes`() {
        // when
        on({ AmountPad() }, tap("+"), tap("2"), look, tap("Enter"), openAgain)

        // then
        seen shouldContainAll listOf("50.00+2", "= 52.00 EUR")
        amount shouldBe 52.0
        lastOf("Enter") shouldContainAll listOf("50.00+2", "= 52.00 EUR")
        words shouldContain "52.00 EUR"
    }

    @Test
    fun `a sum below zero isn't entered, and the amount pad stays open on it`() {
        // when
        on({ AmountPad() }, tap("−"), tap("7"), tap("5"), tap("Enter"))

        // then
        words shouldContainAll listOf("50.00−75", "= -25.00 EUR", "Enter")
        open shouldBe true
        amount shouldBe 50.0
    }

    @Test
    fun `a sum divided by zero isn't entered either`() {
        // when
        on({ AmountPad() }, tap("÷"), tap("0"), tap("Enter"))

        // then
        words shouldContainAll listOf("50.00÷0", "Enter")
        words.filter { "=" in it } shouldBe emptyList()
        open shouldBe true
        amount shouldBe 50.0
    }

    @Test
    fun `an amount that can be below zero has a button that turns it`() {
        // when
        on({ AmountPad(canBeBelowZero = true) }, tap("+/-"), look, tap("−"), tap("5"), tap("Enter"))

        // then
        seen shouldContain "-50.00 EUR"
        amount shouldBe -55.0
    }

    @Test
    fun `an amount that can be left empty is entered as 0`() {
        // when
        on({ AmountPad(emptyAmount = "Any amount") }, tapNamed("Backspace"), look, tap("Enter"))

        // then
        seen shouldContain "Any amount"
        amount shouldBe 0.0
        open shouldBe false
    }

    @Test
    fun `any other amount isn't entered with nothing typed`() {
        // when
        on({ AmountPad() }, tapNamed("Backspace"), tap("Enter"))

        // then
        words shouldContainAll listOf("0 EUR", "Enter")
        amount shouldBe 50.0
        open shouldBe true
    }

    @Test
    fun `a whole number's pad has no separator`() {
        // when
        on({ AmountPad(decimals = 0) }, tap("7"))

        // then
        words shouldContain "7 EUR"
        words shouldNotContain "."
    }

    @Test
    fun `backspace held clears the amount pad`() {
        // when
        on({ AmountPad() }, tap("+"), tap("2"), holdNamed("Backspace"), look, tap("7"))

        // then
        seen shouldContain "0 EUR"
        words shouldContain "7 EUR"
    }

    @Test
    fun `a description keeps its button as it's added, and its words as it's deleted`() {
        // when
        on({ Description() }, type("Rent", field = 0), tap("Add"), openAgain, tapNamed("Delete"))

        // then
        lastOf("Description") shouldContainAll listOf("Rent", "Add")
        val deleting = read.last { "Description" in it }
        deleting shouldContainAll listOf("Rent", "Save")
        deleting shouldNotContain "Add"
        description shouldBe null
        open shouldBe false
    }

    @Test
    fun `a new description isn't added with only spaces typed, and has nothing to delete`() {
        // given
        val nothingToDelete = { shouldThrow<NoSuchElementException>(tapNamed("Delete")) }

        // when
        on({ Description() }, tap("Add"), type("  ", field = 0), tap("Add"), { nothingToDelete() })

        // then
        open shouldBe true
        description shouldBe null
    }

    @Test
    fun `a description is saved once it's another than it opened with`() {
        // given
        description = "Rent"
        val stillOpen = { open shouldBe true }

        // when
        on(
            { Description() },
            tap("Save"),
            type("Rent and bills", field = 0),
            type("Rent", field = 0),
            tap("Save"),
            { stillOpen() },
            type("Rent and bills", field = 0),
            tap("Save"),
        )

        // then
        description shouldBe "Rent and bills"
        open shouldBe false
    }

    @Test
    fun `a description emptied stays as it was until it's saved, and then there's none`() {
        // given
        description = "Rent"
        val stillThere = { description shouldBe "Rent" }

        // when
        on(
            { Description() },
            type("", field = 0),
            closeSheet(),
            { stillThere() },
            openAgain,
            type(" ", field = 0),
            tap("Save"),
        )

        // then
        description shouldBe null
        open shouldBe false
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
    fun `the question before a delete keeps its words and its button, though its page cleared what it names`() {
        // when
        on({ DeleteQuestion() }, tap("Continue"))

        // then
        lastOf("Delete Bank?") shouldContainAll listOf("Its transactions are deleted too", "Continue")
        read.flatten() shouldNotContain "Delete ?"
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
    fun `a question keeps all it reads as it closes, though its page has changed that by then`() {
        // given
        description = "Its amounts keep their numbers"

        // when: what it asks about is gone once it's answered
        on({ Question() }, tap("Change Currency"))

        // then
        read.last { it.isNotEmpty() } shouldBe listOf("Currency", "Its amounts keep their numbers", "Change Currency")
        open shouldBe false
    }

    @Test
    fun `the currency picked is the one saved, though the dialog's page changes meanwhile`() {
        // when
        on({ Currency() }, type("us dollar", field = 0), tap("USD"), { title = "Set currency" }, tap("Save"))

        // then
        savedCurrency shouldBe "USD"
    }

    @Test
    fun `a currency's name of two words can be typed a letter at a time, the space between them too`() {
        // when
        on({ Currency() }, type("swiss ", field = 0), look, type("swiss f", field = 0), tap("CHF"), tap("Save"))

        // then
        seen shouldContain "swiss "
        savedCurrency shouldBe "CHF"
    }

    @Test
    fun `a transaction's type is set as it's tapped, and Done leaves it as it is`() {
        listOf("Income" to INCOME, "Expense" to EXPENSE, "Transfer" to TRANSFER).forEach { (name, chosen) ->
            // when
            on({ Type() }, tap(name))

            // then
            type shouldBe chosen
            open shouldBe false

            // when
            type = null
            on({ Type(initial = chosen) }, openAgain, tap("Done"))

            // then
            type shouldBe chosen
            open shouldBe false
            open = true
        }
    }

    @Test
    fun `what can't be a transfer isn't asked whether it's one`() {
        // when
        on({ Type(transfer = false) })

        // then
        words shouldContainAll listOf("Income", "Expense")
        words shouldNotContain "Transfer"
    }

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
    private fun BoxWithConstraintsScope.AmountPad(
        canBeBelowZero: Boolean = false,
        decimals: Int = 2,
        emptyAmount: String? = null,
    ) = AmountModal(
        visible = open,
        title = "Amount",
        currency = currency,
        initialAmount = amount,
        canBeBelowZero = canBeBelowZero,
        decimalCountMax = decimals,
        emptyAmount = emptyAmount,
        restart = amount,
        dismiss = close,
    ) { amount = it }

    @Composable
    private fun BoxWithConstraintsScope.Description() = DescriptionModal(
        visible = open,
        description = description,
        onDescriptionChanged = { description = it },
        dismiss = close,
    )

    // Its page has nothing to name once it's closed.
    @Composable
    private fun BoxWithConstraintsScope.DeleteQuestion() = DeleteModal(
        title = if (open) "Delete Bank?" else "Delete ?",
        description = if (open) "Its transactions are deleted too" else "",
        buttonText = if (open) "Continue" else "Delete",
        iconStart = null,
        visible = open,
        dismiss = close,
        onDelete = close,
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
    private fun BoxWithConstraintsScope.Question() = QuestionModal(
        title = title,
        description = description.orEmpty(),
        buttonText = "Change $title",
        visible = open,
        dismiss = close,
    ) {
        title = ""
        description = null
        open = false
    }

    @Composable
    private fun BoxWithConstraintsScope.Currency() = CurrencyModal(
        title = title,
        initialCurrency = NivyCurrency.fromCode("EUR"),
        visible = open,
        dismiss = close,
    ) { savedCurrency = it }

    @Composable
    private fun BoxWithConstraintsScope.Type(initial: TransactionType = EXPENSE, transfer: Boolean = true) =
        ChangeTransactionTypeModal(
            visible = open,
            includeTransferType = transfer,
            initialType = initial,
            dismiss = close,
        ) { type = it }

    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) {
            NivyPreview {
                // The keypad asks the app for a setting of its own, which a preview doesn't have.
                CompositionLocalProvider(LocalInspectionMode provides true) { dialog() }
            }
        }
}
