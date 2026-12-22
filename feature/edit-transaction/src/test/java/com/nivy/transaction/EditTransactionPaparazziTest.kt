package com.nivy.transaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.isLight
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.domain.data.CustomExchangeRateState
import com.nivy.wallet.ui.component.tags.ShowTagModal
import com.nivy.wallet.ui.edit.core.CardMenuItems
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The transaction editor as it opens a new transaction and existing ones: paid by card, left out of
 * the statistics, a planned payment's, a transfer between currencies; with its category and tag
 * dialogs, its menus open, and on a narrow phone.
 */
@OptIn(ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class EditTransactionPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a new expense`() = shot {
        // Filled in from a quick add with its amount: a new one without opens the amount panel at once.
        Editor(NewExpense, screen = EditTransactionScreen(null, TransactionType.EXPENSE, amount = 42.5))
    }

    @Test
    fun `snapshot an expense`() = shot {
        Editor(Base)
    }

    @Test
    fun `snapshot an expense paid with a credit card`() = shot {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot an expense left out of the statistics`() = shot {
        Editor(Deposit)
    }

    @Test
    fun `snapshot a planned payment's occurrence`() = shot {
        Editor(PlannedRent)
    }

    @Test
    fun `snapshot an income`() = shot {
        Editor(
            Base.copy(
                transactionType = TransactionType.INCOME,
                initialTitle = "Salary",
                amount = 2_100.0,
                category = Salary,
                description = null,
                transactionAssociatedTags = persistentListOf(),
            )
        )
    }

    // A loan record's: the loan sets its type, which the toolbar names without offering a change.
    @Test
    fun `snapshot a loan record`() = shot {
        val caption = stringResource(R.string.this_transaction_is_associated_with_loan_record, "Anna")
        Editor(LoanRecord.copy(displayLoanHelper = LoanRecord.displayLoanHelper.copy(loanCaption = caption)))
    }

    @Test
    fun `snapshot a transfer with an exchange rate`() = shot {
        Editor(Transfer)
    }

    @Test
    fun `snapshot a large transfer with an exchange rate`() = shot {
        Editor(
            Transfer.copy(
                amount = 1_250.0,
                customExchangeRateState = Transfer.customExchangeRateState.copy(convertedAmount = 1_350.0),
            )
        )
    }

    // A popup isn't drawn here: the menu's items in its surface, where it opens under its button.
    @Test
    fun `snapshot the toolbar menu`() = shot {
        Editor(PaidByCard)
        InPlaceMenu(Modifier.align(Alignment.TopEnd).padding(top = ToolbarMenuTop, end = ToolbarMenuEnd)) {
            EditorMenuItems(
                actions = editorActions(saved = true, repeatable = true, canBecomePlanned = false),
                onAction = {},
            )
        }
    }

    @Test
    fun `snapshot the card menu`() = shot {
        Editor(PaidByCard)
        InPlaceMenu(Modifier.padding(start = 16.dp, top = CardMenuTop)) {
            CardMenuItems(
                cards = PaidByCard.creditCards,
                selected = SampleVisa,
                hasChargeDate = true,
                canMoveEarlier = true,
                onSelect = {},
                onMove = {},
            )
        }
    }

    @Test
    fun `snapshot an expense paid with a credit card on a narrow phone`() = narrowShot {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot a transfer with an exchange rate on a narrow phone`() = narrowShot {
        Editor(Transfer)
    }

    @Test
    fun `snapshot the category dialog`() = shot {
        Editor(Base.copy(description = null, transactionAssociatedTags = persistentListOf()))
        ChooseCategoryModal(
            visible = true,
            initialCategory = SampleGroceries,
            categories = Categories,
            mostUsed = persistentListOf(SampleGroceries, Rent),
            showCategoryModal = {},
            onCategoryChanged = {},
            dismiss = {},
        )
    }

    @Test
    fun `snapshot the tag dialog`() = shot {
        Editor(Base.copy(description = null))
        ShowTagModal(
            visible = true,
            allTagList = Tags,
            selectedTagList = persistentListOf(SampleHoliday.id),
            onDismiss = {},
            onTagAdd = {},
            onTagEdit = { _, _ -> },
            onTagDelete = {},
            onTagSelected = {},
            onTagDeSelected = {},
            // Focusing asks for the keyboard, and the screenshot tests' renderer can crash
            // starting it (the input method's latency tracker, on a thread it starts).
            focusSearch = false,
            onTagSearch = {},
        )
    }

    // On a phone 360 dp wide, as many are.
    private fun narrowShot(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = NarrowWidth))
        shot(content)
    }

    // The app's theme on a clock stopped at FixedTime, so dates read the same on every run.
    private fun shot(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val dark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                content()
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxWithConstraintsScope.Editor(
    state: EditTransactionViewState,
    // An existing transaction: a new one opens the amount panel at once.
    screen: EditTransactionScreen = EditTransactionScreen(
        initialTransactionId = UUID(0, 1),
        type = state.transactionType,
    ),
) {
    UI(screen = screen, state = state, onEvent = {})
}

// A menu's items as the dropdown draws them: in its shape and color, with its edge in dark, raised as
// it is.
@Composable
private fun InPlaceMenu(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = if (colors.isLight()) null else BorderStroke(1.dp, colors.surfaceVariant),
        tonalElevation = MenuDefaults.TonalElevation,
        shadowElevation = MenuDefaults.ShadowElevation,
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .width(IntrinsicSize.Max),
            content = content,
        )
    }
}

/** November 7, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

// 360 dp, at the Pixel 6 Pro's 3.5 px a dp.
private const val NarrowWidth = 1260

// Where the menus open: under the toolbar's menu button, its right edge on the button's, and under
// the card chip of the expense paid by card.
private val ToolbarMenuTop = 64.dp
private val ToolbarMenuEnd = 84.dp
private val CardMenuTop = 348.dp

// Stored colors are the palette's own: minimal colors turn them grey where they're drawn.
private val Salary = category("Salary", Palette.Yellow, "work")
private val Rent = category("Rent", Palette.Orange, "house")
private val Categories = persistentListOf(SampleGroceries, Salary, Rent)

private val Tags = persistentListOf(SampleHoliday, tag("Work"), tag("Family"))

// The expense, saved and paid: a planned payment can repeat it.
private val Base = SampleExpense.copy(categories = Categories, tags = Tags)

// Nothing set yet but the amount, from the bank, which has a credit card.
private val NewExpense = Base.copy(
    initialTitle = null,
    description = null,
    dateTime = null,
    category = null,
    transactionAssociatedTags = persistentListOf(),
    creditCards = persistentListOf(SampleVisa),
    repeatable = false,
)

private val Deposit = Base.copy(
    initialTitle = "Flat deposit",
    amount = 10_000.0,
    category = Rent,
    description = "Paid back when we move out",
    transactionAssociatedTags = persistentListOf(),
    leftOut = true,
)

private val PaidByCard = Deposit.copy(
    transactionAssociatedTags = persistentListOf(SampleHoliday.id, Tags[1].id),
    creditCards = persistentListOf(SampleVisa),
    creditCard = SampleVisa,
    chargeDate = SampleCharge,
    canMoveChargeEarlier = true,
)

// The rent planned for the 20th, not paid yet: its due date, no date of its own.
private val PlannedRent = Base.copy(
    initialTitle = "Rent",
    amount = 950.0,
    category = Rent,
    description = null,
    transactionAssociatedTags = persistentListOf(),
    dateTime = null,
    dueDate = SampleDue,
    repeatable = false,
)

// Money paid back on a loan, which the loan's record made.
private val LoanRecord = Base.copy(
    initialTitle = "Paid back to Anna",
    amount = 200.0,
    category = null,
    description = null,
    transactionAssociatedTags = persistentListOf(),
    displayLoanHelper = EditTransactionDisplayLoan(isLoan = true, isLoanRecord = true),
)

private val Transfer = SampleTransfer.copy(
    initialTitle = "Savings",
    amount = 100.0,
    category = null,
    description = null,
    transactionAssociatedTags = persistentListOf(),
    categories = Categories,
    tags = Tags,
    customExchangeRateState = CustomExchangeRateState(
        showCard = true,
        fromCurrencyCode = "EUR",
        toCurrencyCode = "USD",
        exchangeRate = 1.08,
        convertedAmount = 108.0,
    ),
)

private fun category(name: String, color: Color, icon: String) = previewCategory(name, color, icon)

private fun tag(name: String) = Tag(
    id = TagId(UUID.nameUUIDFromBytes(name.toByteArray())),
    name = NotBlankTrimmedString.unsafe(name),
    creationTimestamp = Instant.parse("2026-01-01T00:00:00Z"),
)
