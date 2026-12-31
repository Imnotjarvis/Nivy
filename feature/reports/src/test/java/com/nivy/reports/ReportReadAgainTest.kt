package com.nivy.reports

import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Test
import java.util.UUID

/** What Reports shows while it reads again what it has on it, and what has changed on it by then. */
class ReportReadAgainTest : ReportViewModelFixture() {
    /** The page after [events], with what it reads of the transactions still on its way. */
    private fun whileReading(vararg events: ReportScreenEvent, verify: ReportScreenState.() -> Unit) {
        val read = CompletableDeferred<Unit>()
        beforeReading = { read.await() }
        report(*events, verify = verify)
        beforeReading = {}
    }

    @Test
    fun `a report opened again is there as it was, and changes at once when it's read`() {
        // given
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {}
        transactions = transactions - groceries

        // when
        whileReading {
            // then
            loading shouldBe false
            transactions shouldContainExactlyInAnyOrder listOf(groceries, flatRent, salary)
            expenses shouldBe 120.0
        }
        report {
            loading shouldBe false
            transactions shouldContainExactlyInAnyOrder listOf(flatRent, salary)
            expenses shouldBe 100.0
        }
    }

    @Test
    fun `a payment paid or skipped in a report leaves it in sight while it's read again`() {
        // given
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {}

        listOf(
            ReportScreenEvent.OnPayOrGet(overdue),
            ReportScreenEvent.SkipTransaction(overdue),
            ReportScreenEvent.SkipTransactions(listOf(overdue)),
        ).forEach { event ->
            // when
            whileReading(event) {
                // then
                loading shouldBe false
                overdueTransactions shouldBe listOf(overdue)
            }
        }
    }

    @Test
    fun `only a filter that isn't the one on the page says that its report is on its way`() {
        val first = filter(accounts = listOf(bank))
        val other = filter(accounts = listOf(dollars))

        // when
        whileReading(ReportScreenEvent.OnFilter(first)) {
            // then
            loading shouldBe true
        }
        report { filter shouldBe first }
        whileReading(ReportScreenEvent.OnFilter(first.copy())) {
            loading shouldBe false
        }
        whileReading(ReportScreenEvent.OnFilter(other)) {
            loading shouldBe true
        }
        whileReading(ReportScreenEvent.OnFilter(other), ReportScreenEvent.OnFilter(first)) {
            loading shouldBe false
            filter shouldBe first
        }
    }

    @Test
    fun `clearing the filter shows the empty page at once, before anything is read again`() {
        // given
        report(ReportScreenEvent.OnFilter(filter())) {}
        coEvery { accountRepository.findAll() } coAnswers { awaitCancellation() }

        // when
        report(ReportScreenEvent.OnFilter(null)) {
            // then
            filter shouldBe null
            hasResults shouldBe false
            loading shouldBe false
            accounts shouldBe listOf(bank, dollars)
        }
    }

    @Test
    fun `with another main currency since, a report's amounts and their code change together`() {
        // given
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank)))) {}
        mainCurrency = Usd

        // when
        whileReading {
            // then
            baseCurrency shouldBe "EUR"
        }
        report { baseCurrency shouldBe "USD" }
    }

    @Test
    fun `a report of everything takes in an account and a category added since`() {
        // given
        report(ReportScreenEvent.OnFilter(filter())) {}
        val cash = account("Cash", Eur)
        val pets = category("Pets")
        val vet = expense(cash, 15.0, "2026-11-12T10:00:00Z", pets)
        accounts = accounts + cash
        categories = categories + pets
        transactions = transactions + vet

        // when
        report {
            // then
            transactions shouldContain vet
            filter?.accounts shouldBe listOf(bank, dollars, cash)
            filter?.categories shouldBe listOf(food, rent, unspecified, pets)
        }
    }

    @Test
    fun `a report of some accounts and categories stays of those, by the names they have now`() {
        // given
        report(ReportScreenEvent.OnFilter(filter(accounts = listOf(bank), categories = listOf(food, rent)))) {}
        val renamed = bank.copy(name = NotBlankTrimmedString.unsafe("Old bank"))
        accounts = listOf(renamed, dollars, account("Cash", Eur))
        categories = listOf(food, category("Pets"))

        // when
        report {
            // then
            filter?.accounts shouldBe listOf(renamed)
            filter?.categories shouldBe listOf(food)
        }
    }

    @Test
    fun `a tag deleted since is no longer in the report's filter`() {
        // given
        val holiday = TagId(UUID.randomUUID())
        val work = TagId(UUID.randomUUID())
        tagged = mapOf(holiday to listOf(groceries.id), work to listOf(diner.id))
        report(ReportScreenEvent.OnFilter(filter(includedTags = listOf(holiday), excludedTags = listOf(work)))) {
            transactions shouldBe listOf(groceries)
        }
        tagged = tagged - holiday

        // when
        report {
            // then
            filter?.includedTags shouldBe emptyList()
            filter?.excludedTags shouldBe listOf(work)
            transactions shouldContainExactlyInAnyOrder listOf(groceries, flatRent, salary)
        }
    }
}
