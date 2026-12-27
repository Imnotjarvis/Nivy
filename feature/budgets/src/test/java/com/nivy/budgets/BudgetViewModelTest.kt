package com.nivy.budgets

import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.model.DisplayBudget
import com.nivy.budgets.range.EarlierSalary
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.split.Carried
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

/** What the Budget tab shows of a month, and what its dialogs save. */
class BudgetViewModelTest : BudgetTabTest() {
    @Test
    fun `a budget for some accounts counts only their expenses`() {
        budgets = listOf(budget("Card", accounts = listOf(card.id)), budget("All"))
        transactions = listOf(
            expense(card, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 20.0, "2026-11-04T10:00:00Z"),
        )

        openBudgets {
            spentOf("Card") shouldBe 30.0
            spentOf("All") shouldBe 50.0
        }
    }

    @Test
    fun `a category budget counts only its categories' expenses`() {
        budgets = listOf(budget("Groceries", categories = listOf(groceries)))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z", groceries),
            expense(bank, 500.0, "2026-11-01T10:00:00Z", rent),
            expense(bank, 5.0, "2026-11-05T10:00:00Z", category = null),
        )

        openBudgets {
            spentOf("Groceries") shouldBe 30.0
        }
    }

    @Test
    fun `only expenses count, not income or transfers`() {
        budgets = listOf(budget("All"))
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            income(bank, 1000.0, "2026-11-01T10:00:00Z"),
            transfer(bank, card, 200.0, "2026-11-02T10:00:00Z"),
        )

        openBudgets {
            spentOf("All") shouldBe 30.0
        }
    }

    @Test
    fun `an expense left out of the statistics counts in no budget`() {
        budgets = listOf(budget("All"))
        val refunded = expense(bank, 10_000.0, "2026-11-02T10:00:00Z")
        transactions = listOf(
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
            refunded.copy(metadata = refunded.metadata.copy(leftOut = true)),
        )

        openBudgets {
            spentOf("All") shouldBe 30.0
        }
    }

    @Test
    fun `spending in another currency counts in the base currency`() {
        budgets = listOf(budget("Dollars", accounts = listOf(dollars.id)))
        transactions = listOf(expense(dollars, 10.0, "2026-11-03T10:00:00Z"))

        openBudgets {
            spentOf("Dollars") shouldBe 5.0
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `the split is loaded with the month, from what the tab read`() {
        transactions = listOf(
            expense(card, 30.0, "2026-11-03T10:00:00Z"),
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
        )

        openBudgets {
            split shouldBe split(Instant.parse("2026-11-01T00:00:00Z"))
            setAsideShare shouldBe 0.2
            fixedSalary shouldBe 2500.0
            salaryFromIncome shouldBe true
        }

        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = NovemberDates,
                paid = transactions.take(1),
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `a past month asks for its own split`() {
        transactions = listOf(
            expense(bank, 40.0, "2026-10-20T10:00:00Z"),
            expense(bank, 30.0, "2026-11-03T10:00:00Z"),
        )

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            split shouldBe split(Instant.parse("2026-10-01T00:00:00Z"))
        }

        coVerify(exactly = 1) {
            monthSplitUseCase.split(
                range = October.toRange(startDateOfMonth = 1, TestTimeConverter(), FixedTime).toCloseTimeRange(),
                paid = transactions.take(1),
                accounts = any(),
                categories = any(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `without a salary, a range has the running month's split for the buckets to be set up from`() {
        // given
        transactions = listOf(expense(bank, 30.0, "2026-11-03T10:00:00Z"))
        coEvery { appPreferences.salaryFromIncome() } returns false
        coEvery { budgetRangeUseCase.range(any(), any(), any(), any(), any(), any()) } answers {
            val range = sampleRange(budgets = arg(4))
            range.copy(parts = range.parts.map { it.copy(salary = 0.0) }.toImmutableList())
        }

        // when
        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime)) {
            // then
            split shouldBe null
            setUpSplit shouldBe split(Instant.parse("2026-11-01T00:00:00Z"))
        }
        coVerify { monthSplitUseCase.split(NovemberDates, paid = transactions, any(), any(), any()) }
    }

    @Test
    fun `a range with a salary, or with each month's income as one, has no buckets to set up`() {
        openBudgets(BudgetScreenEvent.OnSetPeriod(AllTime)) { setUpSplit shouldBe null }
        coEvery { appPreferences.salaryFromIncome() } returns false
        openBudgets { setUpSplit shouldBe null }
    }

    @Test
    fun `saving the buckets stores them and loads again`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null) }
        coVerify(exactly = 2) { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) }
    }

    @Test
    fun `saving the buckets with the salary taken from each month's income stores that too`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, fromIncome = true))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null, fromIncome = true) }
    }

    @Test
    fun `saving the buckets stores the month the spending money carries over from`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = June))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = June) }
    }

    @Test
    fun `the phone clicks for a budget added or edited, and for the buckets saved`() {
        openBudgets(
            BudgetScreenEvent.OnCreateBudget(
                name = NotBlankTrimmedString.unsafe("Food"),
                amount = PositiveDouble.unsafe(300.0),
                categories = emptyList(),
                accounts = emptyList(),
            ),
            BudgetScreenEvent.OnEditBudget(budget("Food")),
            BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null),
        )

        verify(exactly = 3) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a budget deleted, or the budgets put in another order, is silent`() {
        openBudgets(
            BudgetScreenEvent.OnDeleteBudget(budget("Food")),
            BudgetScreenEvent.OnReorder(emptyList()),
        )

        coVerify(exactly = 1) { deleteWithUndo.budget(any()) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `another order moves the budgets as they are now, not as the dialog had them`() {
        // given: since the dialog read them, one was changed on its page, and one deleted
        val (food, rent, gifts) = listOf(budget("Food"), budget("Rent"), budget("Gifts"))
        budgets = listOf(food, rent, gifts)
        val dialog = listOf(gifts, rent, food).map { DisplayBudget(it, spentAmount = 0.0) }
        val changed = food.copy(amount = PositiveDouble.unsafe(300.0))
        budgets = listOf(changed, gifts)

        // when
        openBudgets(BudgetScreenEvent.OnReorder(dialog))

        // then
        coVerify(exactly = 1) {
            budgetRepository.saveMany(listOf(gifts.copy(orderNum = 0.0), changed.copy(orderNum = 1.0)))
        }
    }

    @Test
    fun `the running month gets what the months from the one picked didn't spend`() {
        coEvery { appPreferences.carrySince() } returns June
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } returns Carried(430.0, June)

        openBudgets {
            carrySince shouldBe June
            carried shouldBe Carried(430.0, June)
        }

        // From June up to November, the month running on the 15th.
        coVerify(exactly = 1) {
            carriedOverUseCase.carried(
                since = June,
                until = YearMonth.of(2026, 11),
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `another month doesn't ask what the months before it didn't spend`() {
        coEvery { appPreferences.carrySince() } returns June
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } returns Carried(430.0, June)

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period shouldBe October
            carrySince shouldBe June
            carried shouldBe null
        }

        // Only November, the month the tab opened on, asked.
        coVerify(exactly = 1) { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the first recorded month comes with the content, for the sheet to offer the months from it`() {
        openBudgets {
            firstMonth shouldBe FirstMonth
        }

        coVerify { budgetRangeUseCase.firstMonth(1) }
    }

    @Test
    fun `saved with another month to carry over from, the page loads again with it and what it carried`() {
        // given: carrying over from June, then August saved
        var since: YearMonth? = June
        coEvery { appPreferences.carrySince() } answers { since }
        coEvery {
            appPreferences.setBuckets(any(), any(), any(), any(), any())
        } answers { since = arg(4) }
        coEvery { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) } answers {
            val from = firstArg<YearMonth>()
            Carried(if (from == June) 430.0 else 120.0, from)
        }

        val save = BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null, carrySince = August)
        openBudgets(save) {
            carrySince shouldBe August
            carried shouldBe Carried(120.0, August)
        }

        coVerify(exactly = 1) {
            carriedOverUseCase.carried(August, YearMonth.of(2026, 11), any(), any(), any(), any())
        }
    }

    @Test
    fun `carrying over from the running month, there's nothing before it to ask for`() {
        coEvery { appPreferences.carrySince() } returns YearMonth.of(2026, 11)

        openBudgets {
            carrySince shouldBe YearMonth.of(2026, 11)
            carried shouldBe null
        }

        coVerify(exactly = 0) { carriedOverUseCase.carried(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a month waiting for its income comes with the salary before it, for its split to be planned from`() {
        // given: November's income not in yet, the salary taken from each month's income; October's came in
        coEvery { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) } answers {
            split(firstArg<ClosedTimeRange>().from).copy(salary = 0.0, fromIncome = true, current = true)
        }
        coEvery { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) } returns
            EarlierSalary(YearMonth.of(2026, 10), 2000.0)

        // when
        openBudgets {
            // then
            earlierSalary shouldBe EarlierSalary(YearMonth.of(2026, 10), 2000.0)
        }

        // Asked for the month before November's, as the tab reads them.
        coVerify(exactly = 1) {
            budgetRangeUseCase.earlierSalary(
                month = YearMonth.of(2026, 11),
                startDayOfMonth = 1,
                accounts = listOf(bank, card, dollars, offBalance),
                categories = emptyList(),
                baseCurrency = "EUR",
            )
        }
    }

    @Test
    fun `before the first income came in, a month waiting for its own has no salary to plan from`() {
        coEvery { monthSplitUseCase.split(NovemberDates, any(), any(), any(), any()) } answers {
            split(firstArg<ClosedTimeRange>().from).copy(salary = 0.0, fromIncome = true, current = true)
        }
        coEvery { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) } returns null

        openBudgets {
            earlierSalary shouldBe null
        }
    }

    @Test
    fun `a month with its salary, or one over that had none, doesn't ask for the salary before it`() {
        // given: November with its salary, October over with no income
        coEvery { monthSplitUseCase.split(any(), any(), any(), any(), any()) } answers {
            val from = firstArg<ClosedTimeRange>().from
            if (from == NovemberDates.from) {
                split(from)
            } else {
                split(from).copy(salary = 0.0, fromIncome = true, spentByDay = persistentListOf(10.0))
            }
        }

        openBudgets(BudgetScreenEvent.OnPreviousMonth) {
            period shouldBe October
            earlierSalary shouldBe null
        }

        coVerify(exactly = 0) { budgetRangeUseCase.earlierSalary(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `set as a share, what's set aside is stored as its part of the salary`() {
        openBudgets(BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 123.0, share = 0.25))

        coVerify { appPreferences.setBuckets(salary = 2000.0, setAside = 500.0, share = 0.25) }
    }

    @Test
    fun `the header's + opens the dialog of a new budget, every account and category to pick from`() {
        openBudgets(BudgetScreenEvent.OnNewBudget) {
            budgetModalData?.budget shouldBe null
            budgetModalData?.baseCurrency shouldBe "EUR"
            budgetModalData?.accounts shouldBe listOf(bank, card, dollars, offBalance)
        }
    }

    @Test
    fun `a new budget keeps its accounts and goes last`() {
        budgets = listOf(budget("First", orderNum = 0.0), budget("Second", orderNum = 1.0))

        openBudgets(
            BudgetScreenEvent.OnCreateBudget(
                name = NotBlankTrimmedString.unsafe("Card"),
                amount = PositiveDouble.unsafe(300.0),
                categories = listOf(groceries),
                accounts = listOf(card.id),
            )
        )

        coVerify {
            budgetRepository.save(
                match {
                    it.name.value == "Card" && it.amount.value == 300.0 &&
                        it.categories == listOf(groceries) && it.accounts == listOf(card.id) &&
                        it.orderNum == 2.0
                }
            )
        }
    }
}
