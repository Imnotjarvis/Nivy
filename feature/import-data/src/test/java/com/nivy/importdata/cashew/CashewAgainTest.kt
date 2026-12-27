package com.nivy.importdata.cashew

import com.nivy.data.model.BudgetId
import com.nivy.data.model.Expense
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.importdata.cashew.LeftOut.Item
import com.nivy.importdata.cashew.LeftOut.Reason
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A Cashew file imported into a wallet that has some of it, or all, from an import before. */
class CashewAgainTest {
    private val everything: CashewFile.() -> Unit = {
        wallet("w1", "Bank")
        wallet("w2", "Savings", order = 1)
        category("c1", "Dining")
        category("c2", "Coffee", main = "c1")
        transaction("t1", -3.5, name = "Espresso", subCategory = "c2", date = "2026-10-01T08:00:00Z")
        transaction("in", 50.0, wallet = "w2", category = "0", name = "Aside", date = "2026-10-02T08:00:00Z")
        transaction("out", -50.0, category = "0", name = "Aside", paired = "in", date = "2026-10-02T08:00:00Z")
        music("s1", date = "2026-10-05T08:00:00Z")
        music("s1::predict::1", date = "2026-11-05T08:00:00Z", paid = false)
        dentist(paid = false)
        transaction("l1", -80.0, name = "Marco", type = CashewType.Credit, date = "2026-10-06T08:00:00Z")
        objective("o1", "Anna", loan = true, income = true)
        transaction("r1", -500.0, loan = "o1", date = "2026-06-01T10:00:00Z")
        transaction("r2", 200.0, name = "First back", loan = "o1", date = "2026-07-01T10:00:00Z")
        budget("b1", "Food", 300.0)
        categoryLimit("cl1", budget = "b1", category = "c1")
    }
    private val imported = wallet().with(plan(build = everything))

    @Test
    fun `the same file again brings nothing, and lists what's in Nivy already`() {
        // when
        val again = plan(imported, everything)

        // then
        again.shouldBringNothing()
        again.found shouldBe 7
        again.imported shouldBe 0
        val (reason, items) = again.leftOut.single()
        reason shouldBe Reason.InNivyAlready
        items shouldBe listOf(
            // The transactions, the planned payments, the loans and the budgets.
            Item("Aside", LocalDate.of(2026, 10, 2)),
            Item("Dining", LocalDate.of(2026, 6, 1)),
            Item("First back", LocalDate.of(2026, 7, 1)),
            Item("Music", LocalDate.of(2026, 10, 5)),
            Item("Espresso", LocalDate.of(2026, 10, 1)),
            Item("Marco", LocalDate.of(2026, 10, 6)),
            Item("Music", LocalDate.of(2026, 11, 5)),
            Item("Dentist", LocalDate.of(2026, 12, 1)),
            Item("Anna", LocalDate.of(2026, 6, 1)),
            Item("Food"),
        )
    }

    @Test
    fun `a newer file brings only what's new in it, on what's in Nivy already`() {
        // when a coffee, a transfer and a budget were added in Cashew since
        val again = plan(imported) {
            everything()
            transaction("t2", -4.0, name = "Latte", subCategory = "c2", date = "2026-10-20T08:00:00Z")
            transaction("in2", 60.0, wallet = "w2", category = "0", date = "2026-10-21T08:00:00Z")
            transaction("out2", -60.0, category = "0", paired = "in2", date = "2026-10-21T08:00:00Z")
            budget("b2", "Fun", 100.0)
        }

        // then
        again.accounts.shouldBeEmpty()
        again.categories.shouldBeEmpty()
        again.tags.shouldBeEmpty()
        val (aside, latte) = again.transactions
        latte.title?.value shouldBe "Latte"
        (latte as Expense).account shouldBe imported.accounts.first().id
        latte.category shouldBe imported.categories.single().id
        again.tagLinks.single().id shouldBe imported.tags.single().id
        again.tagLinks.single().associatedId.value shouldBe latte.id.value
        aside.time shouldBe Instant.parse("2026-10-21T08:00:00Z")
        again.budgets.single().name.value shouldBe "Fun"
        again.found shouldBe 10
        again.imported shouldBe 3
        // Food's limits stayed out at the import before
        again.leftOut.map { it.reason } shouldBe listOf(Reason.InNivyAlready)
    }

    @Test
    fun `what was edited in Nivy since stays, and what's new lands on it`() {
        // given an account and a category with other names, and a coffee of another price
        val edited = imported.copy(
            accounts = imported.accounts.map { it.copy(name = NotBlankTrimmedString.unsafe("${it.name.value} 2")) },
            categories = imported.categories.map { it.copy(name = NotBlankTrimmedString.unsafe("Eating out")) },
            transactions = imported.transactions.map {
                if (it is Expense && it.title?.value == "Espresso") {
                    it.copy(value = it.value.copy(amount = PositiveDouble.unsafe(2.5)), title = null)
                } else {
                    it
                }
            },
            budgets = imported.budgets.map { it.copy(amount = PositiveDouble.unsafe(250.0)) },
        )

        // when
        val again = plan(edited) {
            everything()
            transaction("t2", -4.0, name = "Latte", date = "2026-10-20T08:00:00Z")
        }

        // then
        again.accounts.shouldBeEmpty()
        again.categories.shouldBeEmpty()
        again.budgets.shouldBeEmpty()
        with(again.transactions.single() as Expense) {
            title?.value shouldBe "Latte"
            account shouldBe edited.accounts.first().id
            category shouldBe edited.categories.single().id
        }
    }

    @Test
    fun `a planned payment paid in Cashew since is paid in Nivy, in the place of the one due`() {
        // given
        val (music, dentist) = imported.plannedPayments
        val due = imported.transactions.filterNot { it.settled }

        // when November's was paid a day late, and the dentist
        val again = plan(imported) {
            wallet("w1", "Bank")
            category("c1", "Dining")
            music("s1", date = "2026-10-05T08:00:00Z")
            music("s1::predict::1", date = "2026-11-06T09:00:00Z", due = "2026-11-05T08:00:00Z")
            music("s1::predict::2", date = "2026-12-05T08:00:00Z", paid = false)
            dentist(paid = true)
        }

        // then
        again.transactions.map { it.id } shouldBe due.map { it.id }
        again.transactions.map { it.settled } shouldBe listOf(true, true)
        again.transactions.map { it.metadata.recurringRuleId } shouldBe listOf(music.id.value, dentist.id.value)
        again.transactions.first().time shouldBe Instant.parse("2026-11-06T09:00:00Z")
        again.plannedPayments.shouldBeEmpty()
        again.paidPlans shouldBe mapOf(music to music.startDate, dentist to dentist.startDate)

        // when it's imported once more
        val onceMore = plan(imported.with(again)) {
            wallet("w1", "Bank")
            category("c1", "Dining")
            music("s1::predict::1", date = "2026-11-06T09:00:00Z", due = "2026-11-05T08:00:00Z")
            music("s1::predict::2", date = "2026-12-05T08:00:00Z", paid = false)
            dentist(paid = true)
        }

        // then
        onceMore.shouldBringNothing()
    }

    @Test
    fun `a planned payment paid in Nivy already isn't brought again, still to pay in Cashew or paid`() {
        // given both paid in Nivy, where a one-time planned payment goes once it's paid
        val paidInNivy = imported.copy(
            transactions = imported.transactions.map {
                if (it.settled) {
                    it
                } else {
                    it.copy(settled = true, time = Now, metadata = it.metadata.copy(paidForDateTime = it.time))
                }
            },
            plannedPayments = imported.plannedPayments.filter { it.interval != null },
        )

        // then
        plan(paidInNivy, everything).shouldBringNothing()

        // when they're paid in Cashew too
        val again = plan(paidInNivy) {
            wallet("w1", "Bank")
            category("c1", "Dining")
            music("s1::predict::1", date = "2026-11-06T09:00:00Z", due = "2026-11-05T08:00:00Z")
            dentist(paid = true)
        }

        // then
        again.shouldBringNothing()
    }

    @Test
    fun `a planned transfer paid in Cashew since stays paid in Nivy once, whatever it's called there`() {
        // given
        fun CashewFile.aside(paid: Boolean) {
            wallet("w1", "Bank")
            wallet("w2", "Savings", order = 1)
            listOf("in" to 100.0, "out" to -100.0).forEach { (pk, amount) ->
                transaction(
                    pk, amount, wallet = if (amount > 0) "w2" else "w1", category = "0", name = "Aside",
                    type = CashewType.Upcoming, paired = "in".takeIf { pk == "out" }, paid = paid,
                    date = "2026-12-01T09:00:00Z",
                )
            }
        }
        val toCome = wallet().with(plan { aside(paid = false) })

        // when
        val again = plan(toCome) { aside(paid = true) }

        // then
        val transfer = again.transactions.single()
        transfer.id shouldBe toCome.transactions.single().id
        transfer.metadata.recurringRuleId shouldBe toCome.plannedPayments.single().id.value
        again.paidPlans.keys.toList() shouldBe toCome.plannedPayments

        // when it gets another title in Nivy, and the file is imported once more
        val paid = toCome.with(again)
        val renamed = paid.copy(
            transactions = paid.transactions.map { (it as Transfer).copy(title = NotBlankTrimmedString.unsafe("Car")) },
        )

        // then
        plan(renamed) { aside(paid = true) }.shouldBringNothing()
    }

    @Test
    fun `a payment left out of the statistics in Nivy stays so once it's paid in Cashew`() {
        // given
        val leftOut = imported.copy(
            transactions = imported.transactions.map {
                if (it.settled) it else it.copy(metadata = it.metadata.copy(leftOut = true))
            },
        )

        // when
        val again = plan(leftOut) {
            wallet("w1", "Bank")
            category("c1", "Dining")
            transaction("t2", -4.0, name = "Latte", date = "2026-10-20T08:00:00Z")
            music("s1::predict::1", date = "2026-11-06T09:00:00Z", due = "2026-11-05T08:00:00Z")
        }

        // then
        again.transactions.map { it.title?.value to it.metadata.leftOut } shouldBe
            listOf("Music" to true, "Latte" to false)
    }

    @Test
    fun `a loan in Nivy already gets what was paid back since, as its record`() {
        // when
        val again = plan(imported) {
            everything()
            transaction("r3", 100.0, name = "Second back", loan = "o1", date = "2026-08-01T10:00:00Z")
        }

        // then
        val anna = imported.loans.first { it.name.value == "Anna" }
        again.loans.shouldBeEmpty()
        val record = again.loanRecords.single()
        record.loan shouldBe anna.id
        record.note?.value shouldBe "Second back"
        again.transactions.single().metadata.loanId shouldBe anna.id.value
        again.transactions.single().metadata.loanRecordId shouldBe record.id.value
    }

    @Test
    fun `what was to be paid back of a loan and was since is its record, in the place of the one due`() {
        // given
        fun CashewFile.loan(paid: Boolean) {
            wallet("w1", "Bank")
            category("c1", "Loans")
            objective("o1", "Anna", loan = true, income = true)
            transaction("r1", -500.0, loan = "o1", date = "2026-06-01T10:00:00Z")
            transaction(
                "r2",
                200.0,
                type = CashewType.Upcoming,
                paid = paid,
                loan = "o1",
                date = "2026-12-01T10:00:00Z",
            )
        }
        val toCome = wallet().with(plan { loan(paid = false) })

        // when
        val again = plan(toCome) { loan(paid = true) }

        // then
        val back = again.transactions.single()
        back.id shouldBe toCome.transactions.single { !it.settled }.id
        back.metadata.loanId shouldBe toCome.loans.single().id.value
        back.metadata.loanRecordId shouldBe again.loanRecords.single().id.value
        again.paidPlans.keys.toList() shouldBe toCome.plannedPayments
        plan(toCome.with(again)) { loan(paid = true) }.shouldBringNothing()
    }

    @Test
    fun `a loan's transaction taken off in Nivy doesn't come back`() {
        // given
        val takenOff = imported.copy(transactions = imported.transactions.filter { it.metadata.loanId == null })

        // then
        plan(takenOff, everything).shouldBringNothing()
    }

    @Test
    fun `what came over under other ids is known by what it holds, each for one`() {
        // given two coffees alike, imported before their ids were made of Cashew's keys
        val coffees: CashewFile.() -> Unit = {
            everything()
            transaction("t2", -3.5, name = "Espresso", date = "2026-10-01T08:00:00Z")
        }
        val before = wallet().with(plan(build = coffees)).withOtherIds()

        // then
        plan(before, coffees).shouldBringNothing()

        // when a third one is as well, and Anna paid back more
        val again = plan(before) {
            coffees()
            transaction("t3", -3.5, name = "Espresso", date = "2026-10-01T08:00:00Z")
            transaction("r3", 100.0, loan = "o1", date = "2026-08-01T10:00:00Z")
        }

        // then
        again.transactions.map { it.title?.value } shouldBe listOf(null, "Espresso")
        again.loanRecords.single().loan shouldBe before.loans.first { it.name.value == "Anna" }.id
    }

    @Test
    fun `a payment that came over to pay under another id is known once it's paid in Cashew`() {
        // given
        val before = imported.withOtherIds()
        val dentist = before.plannedPayments.single { it.interval == null }

        // when
        val again = plan(before) {
            wallet("w1", "Bank")
            category("c1", "Dining")
            dentist(paid = true)
        }

        // then
        val due = before.transactions.single { it.metadata.recurringRuleId == dentist.id.value }
        again.transactions.single().id shouldBe due.id
        again.paidPlans.keys.toList() shouldBe listOf(dentist)
    }

    @Test
    fun `a planned payment like one that came over under another id is still a new one`() {
        // given
        val before = imported.withOtherIds()

        // when another Music is planned, from before the one that's there
        val again = plan(before) {
            everything()
            music("s2", date = "2026-10-02T08:00:00Z", paid = false)
        }

        // then
        again.plannedPayments.single().startDate shouldBe Instant.parse("2026-10-02T08:00:00Z")
    }

    @Test
    fun `another Cashew's first wallet isn't this one's, though its key is the same`() {
        // given
        val mine = wallet().with(plan { wallet("0", "Bank") })

        // when
        val again = plan(mine) { wallet("0", "Cash", created = "2026-03-01T09:00:00Z") }

        // then
        again.accounts.single().name.value shouldBe "Cash"
    }

    private fun CashewPlan.shouldBringNothing() {
        accounts.shouldBeEmpty()
        categories.shouldBeEmpty()
        tags.shouldBeEmpty()
        transactions.shouldBeEmpty()
        tagLinks.shouldBeEmpty()
        plannedPayments.shouldBeEmpty()
        paidPlans shouldBe emptyMap()
        loans.shouldBeEmpty()
        loanRecords.shouldBeEmpty()
        budgets.shouldBeEmpty()
    }

    // What imports wrote when each row's id was a random one.
    private fun NivyWallet.withOtherIds(): NivyWallet {
        val others = mutableMapOf<UUID, UUID>()
        fun other(id: UUID): UUID = others.getOrPut(id) { UUID.randomUUID() }
        return copy(
            transactions = transactions.map {
                it.copy(
                    id = TransactionId(other(it.id.value)),
                    metadata = it.metadata.copy(
                        recurringRuleId = it.metadata.recurringRuleId?.let(::other),
                        loanId = it.metadata.loanId?.let(::other),
                        loanRecordId = it.metadata.loanRecordId?.let(::other),
                    ),
                )
            },
            plannedPayments = plannedPayments.map { it.copy(id = PlannedPaymentRuleId(other(it.id.value))) },
            loans = loans.map { it.copy(id = LoanId(other(it.id.value))) },
            loanRecords = loanRecords.map {
                it.copy(id = LoanRecordId(other(it.id.value)), loan = LoanId(other(it.loan.value)))
            },
            budgets = budgets.map { it.copy(id = BudgetId(other(it.id.value))) },
        )
    }

    private fun CashewFile.music(pk: String, date: String, due: String? = null, paid: Boolean = true) = transaction(
        pk, -9.99, name = "Music", type = CashewType.Subscription, repeat = CashewRepeat.Monthly,
        repeatEvery = 1, date = date, dueDate = due, paid = paid,
    )

    private fun CashewFile.dentist(paid: Boolean) = transaction(
        "u1",
        -80.0,
        name = "Dentist",
        type = CashewType.Upcoming,
        date = "2026-12-01T09:00:00Z",
        paid = paid,
    )
}
