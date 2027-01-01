package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModal
import com.nivy.wallet.ui.theme.modal.edit.CategoryModalData
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.UUID

/**
 * A dialog drawn anew while its page's view model holds it open, as once the app is unlocked or as Android recreates
 * the page: it has what was typed and chosen in it, and the keyboard doesn't come up over it.
 */
class DialogsDrawnAnewTest : PageTapTest() {
    private val lock = TestLock()

    // As the view models hold them.
    private var category by mutableStateOf<CategoryModalData?>(null)
    private var period by mutableStateOf<ChoosePeriodModalData?>(null)
    private var open by mutableStateOf(true)

    private val created = mutableListOf<CreateCategoryData>()
    private val picked = mutableListOf<TimePeriod>()
    private var amount: Double? = null

    private var typedInName: Boolean? = null
    private val lookAtName = { typedInName = isTypedIn(field = 0) }

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `a new category keeps its name and its color, and is added with them`() {
        // given
        category = CategoryModalData(category = null)

        // when
        on(
            { CategoryDialog() },
            type("Groceries", field = 0),
            type(OrangeCode, field = 1),
            *lock.steps,
            tap("Add"),
        )

        // then
        created.single().name shouldBe "Groceries"
        created.single().color.toArgb() shouldBe Palette.Orange.toArgb()
    }

    @Test
    fun `the keyboard comes up as the dialog opens, and not again by itself`() {
        // given
        category = CategoryModalData(category = null)

        // when
        on({ CategoryDialog() }, lookAtName)

        // then
        typedInName shouldBe true

        // when
        on({ CategoryDialog() }, *lock.steps, lookAtName)

        // then
        typedInName shouldBe false

        // when: opened again
        on({ CategoryDialog() }, *lock.steps, closeSheet(), { category = CategoryModalData(null) }, lookAtName)

        // then
        typedInName shouldBe true
    }

    @Test
    fun `a dialog closed once the app was unlocked, and opened again, starts anew`() {
        // given
        category = CategoryModalData(category = null)

        // when
        on(
            { CategoryDialog() },
            type("Groceries", field = 0),
            *lock.steps,
            closeSheet(),
            { category = CategoryModalData(null) },
        )

        // then
        read.flatten() shouldContain "Groceries"
        words shouldContain "Create category"
        words shouldNotContain "Groceries"
    }

    @Test
    fun `the period chosen, and the year in sight, are there for Done`() {
        // given
        period = ChoosePeriodModalData(period = TimePeriod(month = Month.fromMonthValue(12), year = 2026))

        // when
        on({ PeriodSheet() }, tapNamed("A year earlier"), tap("March"), *lock.steps, tap("Done"))

        // then
        words shouldContain "2025"
        picked shouldBe listOf(TimePeriod(month = Month.fromMonthValue(3), year = 2025))
    }

    @Test
    fun `the amount pad keeps the sum typed on it`() {
        // when
        on({ AmountPad() }, *keys("12.50+30"), *lock.steps, tap("Enter"))

        // then
        amount shouldBe 42.5
    }

    @Test
    fun `but not once the phone writes numbers otherwise, as they'd be read as others`() {
        // given: as in another language of the phone's
        val chooseComma = { AppNumberFormat.chosen = NumberDisplayFormat.COMMA }
        val (locked, unlocked) = lock.steps

        // when
        on({ AmountPad() }, *keys("1234.5"), locked, chooseComma, unlocked)

        // then
        words shouldContain "50,00 EUR"
    }

    @Test
    fun `a name typed to confirm a deletion is still there`() {
        // when
        on({ DeleteByName() }, type("Bank", field = 0), *lock.steps)

        // then
        words shouldContainAll listOf("Confirm deletion", "Bank")
    }

    @Composable
    private fun BoxWithConstraintsScope.CategoryDialog() = CategoryModal(
        modal = category,
        onCreateCategory = { created += it },
        onEditCategory = {},
        dismiss = { category = null },
    )

    @Composable
    private fun BoxWithConstraintsScope.PeriodSheet() =
        ChoosePeriodModal(modal = period, dismiss = {}) { picked += it }

    @Composable
    private fun BoxWithConstraintsScope.AmountPad() = AmountModal(
        id = retain { UUID.randomUUID() },
        visible = open,
        title = "Amount",
        currency = "EUR",
        initialAmount = 50.0,
        dismiss = { open = false },
    ) { amount = it }

    @Composable
    private fun BoxWithConstraintsScope.DeleteByName() = DeleteConfirmationModal(
        title = "Confirm deletion",
        description = "Type the account's name to delete it",
        visible = open,
        enableDeletionButton = true,
        onAccountNameChange = {},
        dismiss = { open = false },
    ) {}

    // On a phone as tall as the longest sheet.
    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps, phone = phoneAt2x(height = 2_400)) {
            lock.Under {
                NivyPreview {
                    // The keypad asks the app for a setting of its own, which a preview doesn't have.
                    CompositionLocalProvider(LocalInspectionMode provides true) { dialog() }
                }
            }
        }

    private companion object {
        val OrangeCode = "%06X".format(Palette.Orange.toArgb() and 0xFFFFFF)
    }
}
