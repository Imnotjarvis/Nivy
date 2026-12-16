package com.nivy.wallet.ui.component.transaction

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.util.UUID

/**
 * On an account's or a category's page, a row leaves out that account's or category's chip, which
 * every row there would repeat; a transfer keeps its two accounts, which say which way the money
 * went. A compact row leaves out its account line on that account's page, a transfer's two accounts
 * staying. Elsewhere, a row shows them all.
 */
class PageChipsTest {
    @Test
    fun `on an account's page, an expense or income from it leaves out its account chip`() {
        // given
        val page = Bank.id.value

        // when
        val shown = listOf(Groceries, Salary).map { showsAccountChip(it, pageAccountId = page) }

        // then
        shown shouldBe listOf(false, false)
    }

    @Test
    fun `on an account's page, a transfer from it or to it keeps its two accounts`() {
        // given
        val pages = listOf(Bank.id.value, Savings.id.value)

        // when
        val shown = pages.map { showsAccountChip(ToSavings, pageAccountId = it) }

        // then
        shown shouldBe listOf(true, true)
    }

    @Test
    fun `on a category's page, a row leaves out that category's chip and keeps its account's`() {
        // given
        val page = Food.id.value

        // when
        val category = chipCategory(Groceries, Categories, pageCategoryId = page)
        val account = showsAccountChip(Groceries, pageAccountId = null)

        // then
        category shouldBe null
        account shouldBe true
    }

    @Test
    fun `elsewhere, a row shows its category's chip and its account's`() {
        // given
        val elsewhere: UUID? = null

        // when
        val category = chipCategory(Groceries, Categories, pageCategoryId = elsewhere)
        val account = showsAccountChip(Groceries, pageAccountId = elsewhere)

        // then
        category shouldBe Food
        account shouldBe true
    }

    @Test
    fun `on its account's page, a compact row leaves out its account line, but a transfer's two accounts stay`() {
        // given
        val page = Bank.id.value

        // when
        val groceries = accountNames(Groceries, Bank, null, pageAccountId = page, deleted = Deleted)
        val toSavings = accountNames(ToSavings, Bank, Savings, pageAccountId = page, deleted = Deleted)

        // then
        groceries shouldBe null
        toSavings shouldBe "Bank → Savings"
    }

    @Test
    fun `elsewhere, a compact row names its account`() {
        // given
        val elsewhere: UUID? = null

        // when
        val groceries = accountNames(Groceries, Bank, null, pageAccountId = elsewhere, deleted = Deleted)

        // then
        groceries shouldBe "Bank"
    }

    private companion object {
        const val Deleted = "Deleted account"

        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val Savings = previewAccount("Savings", color = Palette.Green, currency = "EUR", id = UUID(0, 11))

        val Food = previewCategory("Food", Palette.Orange, "groceries", id = UUID(0, 20))
        val Categories = listOf(Food, previewCategory("Transport", Palette.Blue3, "transport", id = UUID(0, 21)))

        val Day: Instant = Instant.parse("2026-11-05T12:00:00Z")

        val Groceries = previewTransaction(
            type = TransactionType.EXPENSE,
            account = Bank,
            amount = 32.5,
            time = Day,
            title = "Groceries",
            category = Food.id,
            id = UUID(0, 1),
        )
        val Salary = previewTransaction(
            type = TransactionType.INCOME,
            account = Bank,
            amount = 1_800.0,
            time = Day,
            title = "Salary",
            id = UUID(0, 2),
        )
        val ToSavings = previewTransaction(
            type = TransactionType.TRANSFER,
            account = Bank,
            amount = 200.0,
            time = Day,
            title = "Savings",
            toAccount = Savings,
            id = UUID(0, 3),
        )
    }
}
