package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

/**
 * An upcoming payment corrected on its own page, as a bill that varies is: its plan, changed or only saved,
 * leaves what was corrected as it is, and changes the rest.
 */
class CorrectedPaymentTest : PlanTest() {
    private val home = CategoryId(UUID.randomUUID())
    private val energy = CategoryId(UUID.randomUUID())
    private val visa = CreditCardId(UUID.randomUUID())

    @Test
    fun `an amount corrected stays, and the plan's own changes reach the rest`() = runTest {
        // given
        val electricity = plan(from = "2026-12-01", to = "2027-02-15")
        save(electricity.expense("2027-01-01").copy(value = eur(72.35)))
        val payments = electricity.payments()

        // when: saved as it is
        electricity.edited()

        // then
        electricity.payments() shouldBe payments

        // when
        electricity.edited { copy(title = text("Electricity"), category = energy, amount = amount(25.0)) }

        // then
        electricity.payments().map { (it as Expense).value } shouldBe listOf(eur(25.0), eur(72.35), eur(25.0))
        electricity.payments().map { it.title }.toSet() shouldBe setOf(text("Electricity"))
        electricity.payments().map { it.category }.toSet() shouldBe setOf(energy)
    }

    @Test
    fun `whatever else was corrected stays too, in a payment moved to another day as well`() = runTest {
        // given: each of January's differs from the plan, and nothing of February's
        val joint = account("Joint")
        val rent = plan(from = "2027-01-01", to = "2027-02-15")
        val named = rent.edited { copy(title = text("Rent"), description = text("Flat"), category = home) }
        val corrected = rent.expense("2027-01-01").let {
            it.copy(
                title = text("Rent and water"),
                description = null,
                category = null,
                account = joint.id,
                metadata = it.metadata.copy(creditCard = visa),
                time = at("2027-01-10"),
            )
        }
        save(corrected)

        // when
        val wallet = account("Wallet")
        named.edited {
            copy(title = text("Home"), description = text("Lease"), category = energy, account = wallet.id)
        }

        // then
        val (january, february) = rent.payments()
        january shouldBe corrected
        february.title shouldBe text("Home")
        february.description shouldBe text("Lease")
        february.category shouldBe energy
        (february as Expense).account shouldBe wallet.id
    }

    @Test
    fun `a one-time payment keeps its corrected amount on its plan's new day, and no other plan's payment does`() =
        runTest {
            // given
            val passport = plan(from = "2026-12-12", to = null, every = null)
            save(passport.expense("2026-12-12").copy(value = eur(72.35)))
            val course = plan(from = "2026-12-01", to = null)
            course.payments().forEach { save((it as Expense).copy(value = eur(72.35))) }

            // when: the course's one payment is another one
            passport.edited { copy(startDate = at("2026-12-28")) }
            course.edited { copy(interval = null, startDate = at("2026-12-28")) }

            // then
            (passport.payments().single() as Expense).value shouldBe eur(72.35)
            (course.payments().single() as Expense).value shouldBe eur(20.0)
        }

    @Test
    fun `an amount on an account in another currency takes no amount of the plan's`() = runTest {
        // given: January's is paid in dollars, 20.00 as the plan says, and February's is 72.35
        val dollars = account("Dollars", currency = "USD")
        val gym = plan(from = "2027-01-01", to = "2027-03-15")
        save(gym.expense("2027-01-01").copy(account = dollars.id, value = usd(20.0)))
        save(gym.expense("2027-02-01").copy(value = eur(72.35)))

        // when
        val dearer = gym.edited { copy(amount = amount(25.0)) }

        // then
        gym.payments().map { (it as Expense).value } shouldBe listOf(usd(20.0), eur(72.35), eur(25.0))

        // when: the plan is paid in dollars too
        dearer.edited { copy(account = dollars.id) }

        // then
        gym.payments().map { (it as Expense).value } shouldBe listOf(usd(20.0), usd(72.35), usd(25.0))
    }

    @Test
    fun `an account corrected goes with the plan's new type, unless a transfer would go to it`() = runTest {
        // given
        val wallet = account("Wallet")
        val savings = account("Savings")
        val fees = plan(from = "2027-01-01", to = "2027-02-15")
        val corrected = fees.expense("2027-01-01")
        save(corrected.copy(account = wallet.id, metadata = corrected.metadata.copy(creditCard = visa)))

        // when: an income isn't paid with a card
        val income = fees.edited { copy(type = TransactionType.INCOME) }

        // then
        val january = fees.payments().first().shouldBeInstanceOf<Income>()
        january.account shouldBe wallet.id
        january.metadata.creditCard shouldBe null

        // when
        val transfer = income.edited { copy(type = TransactionType.TRANSFER, toAccount = savings.id) }

        // then
        fees.payments().map { it.sides() } shouldBe
            listOf(wallet.id to savings.id, fees.account to savings.id)

        // when
        transfer.edited { copy(toAccount = wallet.id) }

        // then
        fees.payments().map { it.sides() } shouldBe
            listOf(fees.account to wallet.id, fees.account to wallet.id)
    }

    @Test
    fun `a payment made a transfer on its page stays one, unless it would go to the account it leaves`() = runTest {
        // given
        val savings = account("Savings")
        val rent = plan(from = "2027-01-01", to = "2027-02-15")
        val january = rent.expense("2027-01-01")
        val transfer = Transfer(
            id = january.id,
            title = null,
            description = null,
            category = null,
            time = january.time,
            settled = false,
            metadata = january.metadata,
            fromAccount = january.account,
            fromValue = january.value,
            toAccount = savings.id,
            toValue = january.value,
        )
        save(transfer)

        // when
        val dearer = rent.edited { copy(amount = amount(25.0)) }

        // then
        rent.payments().first() shouldBe transfer.copy(fromValue = eur(25.0), toValue = eur(25.0))

        // when: paid from the account it goes to
        dearer.edited { copy(account = savings.id) }

        // then
        rent.payments().map { (it as Expense).account } shouldBe listOf(savings.id, savings.id)
    }

    @Test
    fun `what a transfer brings stays until what leaves or where it goes changes, then it's at the day's rate`() =
        runTest {
            // given: planned at 1.25; February's goes to another account, at a rate typed on its page
            rate("USD", perEuro = 1.25)
            val dollars = account("Dollars", currency = "USD")
            val broker = account("Broker", currency = "USD")
            val saving = transferPlan(to = dollars)
            save((saving.payment("2027-02-01") as Transfer).copy(toAccount = broker.id, toValue = usd(26.0)))
            rate("USD", perEuro = 1.5)

            // when
            val named = saving.edited { copy(title = text("Savings")) }

            // then
            saving.arriving() shouldBe listOf(dollars.id to 25.0, broker.id to 26.0, dollars.id to 25.0)

            // when
            named.edited { copy(amount = amount(40.0)) }

            // then
            saving.arriving() shouldBe listOf(dollars.id to 60.0, broker.id to 60.0, dollars.id to 60.0)
        }

    // 20 euros a month from January to March.
    private suspend fun transferPlan(to: Account) = plan(from = "2027-01-01", to = "2027-03-15")
        .edited { copy(type = TransactionType.TRANSFER, toAccount = to.id) }

    private suspend fun PlannedPaymentRule.expense(date: String) = payment(date) as Expense

    private suspend fun PlannedPaymentRule.arriving() = payments().map {
        val transfer = it as Transfer
        transfer.toAccount to transfer.toValue.amount.value
    }

    private fun Transaction.sides() = (this as Transfer).let { it.fromAccount to it.toAccount }

    private fun text(text: String) = NotBlankTrimmedString.unsafe(text)
    private fun amount(amount: Double) = PositiveDouble.unsafe(amount)
    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)
    private fun usd(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe("USD"))
}
