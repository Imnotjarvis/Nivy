package com.nivy.data.dao

import com.nivy.base.model.IntervalType
import com.nivy.base.model.LoanType
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeKnownShopDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.dao.fake.FakePaymentNotificationDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeQuickAddDao
import com.nivy.data.db.dao.fake.FakeSimulationDao
import com.nivy.data.db.dao.fake.FakeTagAssociationDao
import com.nivy.data.db.dao.fake.FakeTagDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.KnownShopEntity
import com.nivy.data.db.entity.LoanEntity
import com.nivy.data.db.entity.LoanRecordEntity
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.QuickAddEntity
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import com.nivy.data.db.entity.TagAssociationEntity
import com.nivy.data.db.entity.TagEntity
import com.nivy.data.db.entity.TransactionEntity
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

/**
 * The fakes answer as the DAOs' SQL does, so that a test passing on a fake would pass on Room:
 * Room's saves are upserts, and the queries' conditions are all there.
 */
class FakeDaosMatchSqlTest {

    @Test
    fun `saving again what has the same key replaces it, as Room's upsert does`() = runTest {
        val accounts = FakeAccountDao()
        val account = AccountEntity("Cash", "EUR", color = 0)
        accounts.save(account)
        accounts.saveMany(listOf(account.copy(name = "Wallet")))
        accounts.findAll() shouldBe listOf(account.copy(name = "Wallet"))

        val categories = FakeCategoryDao()
        val category = CategoryEntity("Food", color = 0)
        categories.save(category)
        categories.saveMany(listOf(category.copy(name = "Groceries")))
        categories.findAll() shouldBe listOf(category.copy(name = "Groceries"))

        val budgets = FakeBudgetDao()
        val budget = BudgetEntity("Food", 400.0, null, null, orderId = 0.0)
        budgets.save(budget)
        budgets.save(budget.copy(amount = 500.0))
        budgets.findAll() shouldBe listOf(budget.copy(amount = 500.0))

        val loans = FakeLoanDao()
        val loan = LoanEntity("Car", 1_000.0, LoanType.BORROW)
        loans.save(loan)
        loans.save(loan.copy(amount = 900.0))
        loans.findAll() shouldBe listOf(loan.copy(amount = 900.0))

        val records = FakeLoanRecordDao()
        val record = LoanRecordEntity(loanId = loan.id, amount = 100.0, dateTime = Now)
        records.save(record)
        records.save(record.copy(amount = 150.0))
        records.findAll() shouldBe listOf(record.copy(amount = 150.0))

        val rules = FakePlannedPaymentDao()
        val rule = PlannedPaymentRuleEntity(Now, 1, null, oneTime = false, TransactionType.EXPENSE, UUID.randomUUID())
        rules.save(rule)
        rules.save(rule.copy(amount = 30.0))
        rules.findAll() shouldBe listOf(rule.copy(amount = 30.0))

        val tags = FakeTagDao()
        val tag = TagEntity(UUID.randomUUID(), "Trip", null, 0, null, 0.0, Now, false, Now)
        tags.save(tag)
        tags.save(listOf(tag.copy(name = "Holiday")))
        tags.findAll() shouldBe listOf(tag.copy(name = "Holiday"))

        val associations = FakeTagAssociationDao()
        val association = TagAssociationEntity(tag.id, UUID.randomUUID(), Now, isDeleted = false)
        associations.save(association)
        associations.save(listOf(association.copy(lastSyncedTime = Later)))
        associations.findAll() shouldBe listOf(association.copy(lastSyncedTime = Later))
    }

    @Test
    fun `a title pattern matches as SQL's LIKE does, a percent sign for any text and letters in any case`() =
        runTest {
            val dao = FakeTransactionDao()
            listOf("Lunch", "lunch at work", "Brunch").forEach { dao.save(transaction(title = it)) }

            dao.findAllByTitleMatchingPattern("LUN%").map { it.title } shouldBe listOf("Lunch", "lunch at work")
        }

    @Test
    fun `a loan's own transaction isn't one of its records'`() = runTest {
        val dao = FakeTransactionDao()
        val loanId = UUID.randomUUID()
        val recordPayment = transaction(loanId = loanId, loanRecordId = UUID.randomUUID())
        val loanPayment = transaction(loanId = loanId)
        dao.save(recordPayment)
        dao.save(loanPayment)

        dao.findLoanTransaction(loanId) shouldBe loanPayment
    }

    @Test
    fun `an account's payments to come are its own and the transfers going to it`() = runTest {
        val dao = FakeTransactionDao()
        val account = UUID.randomUUID()
        val own = transaction(dueDate = Later).copy(accountId = account)
        val incoming = transaction(dueDate = Later).copy(type = TransactionType.TRANSFER, toAccountId = account)
        dao.save(own)
        dao.save(incoming)
        dao.save(transaction(dueDate = Later))

        dao.findAllDueToBetweenByAccount(Now, Later, account).toSet() shouldBe setOf(own, incoming)
    }

    @Test
    fun `what's due comes by its due date, the first due first, as ORDER BY does`() = runTest {
        val dao = FakeTransactionDao()
        val category = UUID.randomUUID()
        val later = transaction(dueDate = Later)
        val first = transaction(dueDate = Now)
        val laterInCategory = transaction(dueDate = Later.minusMillis(1)).copy(categoryId = category)
        val firstInCategory = transaction(dueDate = Now.plusMillis(1)).copy(categoryId = category)
        dao.saveMany(listOf(later, laterInCategory, firstInCategory, first))

        dao.findAllDueToBetween(Now, Later) shouldBe listOf(first, firstInCategory, laterInCategory, later)
        dao.findAllDueToBetweenByAccount(Now, Later, Account) shouldBe
            listOf(first, firstInCategory, laterInCategory, later)
        dao.findAllDueToBetweenByCategory(Now, Later, category) shouldBe listOf(firstInCategory, laterInCategory)
        dao.findAllDueToBetweenByCategoryUnspecified(Now, Later) shouldBe listOf(first, later)
    }

    @Test
    fun `deleting an account's planned payments takes the transfers into it too`() = runTest {
        val dao = FakePlannedPaymentDao()
        val account = UUID.randomUUID()
        val other = rule(accountId = UUID.randomUUID())
        dao.save(rule(accountId = account))
        dao.save(rule(accountId = UUID.randomUUID()).copy(type = TransactionType.TRANSFER, toAccountId = account))
        dao.save(other)

        dao.deleteAllByAccountId(account)

        dao.findAll() shouldBe listOf(other)
    }

    @Test
    fun `deleting a planned payment rule's unpaid payments keeps the paid ones`() = runTest {
        val dao = FakeTransactionDao()
        val ruleId = UUID.randomUUID()
        val paid = transaction(recurringRuleId = ruleId, dateTime = Now)
        dao.save(transaction(recurringRuleId = ruleId, dueDate = Later))
        dao.save(paid)

        dao.deletedByRecurringRuleIdAndNoDateTime(ruleId)

        dao.findAll() shouldBe listOf(paid)
    }

    @Test
    fun `a tag's name matches a search in any case and anywhere in it, as SQL's LIKE does`() = runTest {
        val dao = FakeTagDao()
        listOf("Trip", "summer trips", "Work").forEach { dao.save(tag(it)) }

        dao.findByText("TRIP").map { it.name } shouldBe listOf("Trip", "summer trips")
    }

    @Test
    fun `the tags on what's asked are found through their links, as the joins do`() = runTest {
        val links = FakeTagAssociationDao()
        val dao = FakeTagDao(associations = links)
        val trip = tag("Trip")
        val work = tag("Work")
        dao.save(trip)
        dao.save(work)
        val lunch = UUID.randomUUID()
        val dinner = UUID.randomUUID()
        links.save(TagAssociationEntity(trip.id, lunch, Now, isDeleted = false))
        links.save(TagAssociationEntity(work.id, lunch, Now, isDeleted = false))
        links.save(TagAssociationEntity(trip.id, dinner, Now, isDeleted = false))
        // A link to a tag that isn't there joins nothing.
        links.save(TagAssociationEntity(UUID.randomUUID(), dinner, Now, isDeleted = false))

        dao.findTagsByAssociatedId(lunch) shouldBe listOf(trip, work)
        dao.findTagsByAssociatedIds(listOf(lunch, dinner)) shouldBe
            mapOf(lunch to listOf(trip, work), dinner to listOf(trip))
        dao.findTagsByAssociatedIds(listOf(UUID.randomUUID())) shouldBe emptyMap()
    }

    @Test
    fun `the sweep deletes the links to transactions that aren't there, and keeps the others`() = runTest {
        val transactions = FakeTransactionDao()
        val links = FakeTagAssociationDao(transactions = transactions)
        val kept = transaction()
        transactions.save(kept)
        val trip = UUID.randomUUID()
        val toKept = TagAssociationEntity(trip, kept.id, Now, isDeleted = false)
        links.save(toKept)
        links.save(TagAssociationEntity(trip, UUID.randomUUID(), Now, isDeleted = false))

        links.deleteLinksOfDeletedTransactions()

        links.findAll() shouldBe listOf(toKept)
    }

    @Test
    fun `a category deleted, or not there, is taken off what names it, and no other is`() = runTest {
        val transactions = FakeTransactionDao()
        val rules = FakePlannedPaymentDao()
        val quickAdds = FakeQuickAddDao()
        val categories = FakeCategoryDao(transactions, rules, quickAdds)
        val food = CategoryEntity(name = "Food", color = 0)
        val pets = CategoryEntity(name = "Pets", color = 0)
        categories.saveMany(listOf(food, pets))
        val transaction = transaction()
        val rule = rule(Account)
        val quickAdd = quickAdd(Account)
        suspend fun categoriesOnceNamed(id: UUID, taken: suspend () -> Unit): List<UUID?> {
            transactions.save(transaction.copy(categoryId = id))
            rules.save(rule.copy(categoryId = id))
            quickAdds.save(quickAdd.copy(categoryId = id))
            taken()
            return transactions.findAll().map { it.categoryId } + rules.findAll().map { it.categoryId } +
                quickAdds.findAll().map { it.categoryId }
        }

        categoriesOnceNamed(food.id) { categories.uncategorizeMissing() } shouldBe List(3) { food.id }
        categoriesOnceNamed(UUID.randomUUID()) { categories.uncategorizeMissing() } shouldBe List(3) { null }
        categoriesOnceNamed(food.id) { categories.deleteById(pets.id) } shouldBe List(3) { food.id }
        categoriesOnceNamed(food.id) { categories.deleteById(food.id) } shouldBe List(3) { null }
    }

    @Test
    fun `quick adds come in their order, smallest first, as ORDER BY does`() = runTest {
        val dao = FakeQuickAddDao()
        val second = quickAdd(Account, orderNum = 2.0)
        val first = quickAdd(Account, orderNum = 1.0)
        dao.save(second)
        dao.save(first)

        dao.findAll() shouldBe listOf(first, second)
    }

    @Test
    fun `deleting an account's quick adds takes the transfers into it too`() = runTest {
        val dao = FakeQuickAddDao()
        val account = UUID.randomUUID()
        val other = quickAdd(UUID.randomUUID())
        dao.save(quickAdd(account))
        dao.save(quickAdd(UUID.randomUUID(), toAccountId = account))
        dao.save(other)

        dao.deleteAllByAccountId(account)

        dao.findAll() shouldBe listOf(other)
    }

    @Test
    fun `simulations and each one's items come in their order, smallest first, as ORDER BY does`() = runTest {
        val dao = FakeSimulationDao()
        val later = SimulationEntity(name = "Holiday", currency = "EUR", orderNum = 2.0)
        val car = SimulationEntity(name = "First car", currency = "EUR", orderNum = 1.0)
        dao.saveMany(listOf(later, car))
        val fuel = simulationItem(car.id, orderNum = 2.0)
        val loan = simulationItem(car.id, orderNum = 1.0)
        val flights = simulationItem(later.id, orderNum = 0.0)
        dao.saveItems(listOf(fuel, loan, flights))

        dao.findAll() shouldBe listOf(car, later)
        dao.findItems(car.id) shouldBe listOf(loan, fuel)
        dao.findAllItems() shouldBe listOf(flights, loan, fuel)
    }

    @Test
    fun `deleting a simulation's items leaves the other simulations' items`() = runTest {
        val dao = FakeSimulationDao()
        val car = UUID.randomUUID()
        val other = simulationItem(UUID.randomUUID())
        dao.saveItems(listOf(simulationItem(car), simulationItem(car), other))

        dao.deleteItemsOf(car)

        dao.findAllItems() shouldBe listOf(other)
    }

    @Test
    fun `the payments read since a time have those of that very moment, the newest first`() = runTest {
        val dao = FakePaymentNotificationDao()
        val atNow = paymentNotification(Now)
        val later = paymentNotification(Later)
        listOf(paymentNotification(Now.minusMillis(1)), atNow, later).forEach { dao.save(it) }

        dao.findSince(Now) shouldBe listOf(later, atNow)
    }

    @Test
    fun `the payments older than a time go, and those of that very moment stay`() = runTest {
        val dao = FakePaymentNotificationDao()
        val atNow = paymentNotification(Now)
        listOf(paymentNotification(Now.minusMillis(1)), atNow).forEach { dao.save(it) }

        dao.deleteOlderThan(Now)

        dao.findSince(Instant.EPOCH) shouldBe listOf(atNow)
    }

    @Test
    fun `an app or a card is one by its kind and its id, both of them its key`() = runTest {
        val dao = FakePaymentSourceDao()
        val card = PaymentSourceEntity(PaymentSourceEntity.Card, "1501", name = null, accountId = Account)
        val app = PaymentSourceEntity(PaymentSourceEntity.App, "1501", name = "Bank", accountId = Account)
        dao.saveMany(listOf(card, app))

        dao.save(card.copy(accountId = Other))
        dao.findAll() shouldBe listOf(card.copy(accountId = Other), app)

        dao.delete(PaymentSourceEntity.Card, "1501")
        dao.findAll() shouldBe listOf(app)
    }

    @Test
    fun `a shop is one by its name, spelled the same`() = runTest {
        val dao = FakeKnownShopDao()
        val pub = KnownShopEntity("the lion pub", transactionId = UUID.randomUUID(), title = "Pub night")
        val bar = KnownShopEntity("bar roma", transactionId = UUID.randomUUID())
        dao.saveMany(listOf(pub, bar))

        dao.save(pub.copy(title = "Darts"))
        dao.findAll() shouldBe listOf(pub.copy(title = "Darts"), bar)
        dao.findByName("bar roma") shouldBe bar
        dao.findByName("Bar Roma") shouldBe null
    }

    private fun paymentNotification(postTime: Instant) = PaymentNotificationEntity(
        id = UUID.randomUUID(),
        packageName = "com.example.bank",
        appName = "Bank",
        postTime = postTime,
        keyMark = 7,
        textMark = 65_535,
        outcome = "Added",
        why = null,
        way = "Spent",
        cents = 1_250,
        currency = "EUR",
        counterpartCents = null,
        counterpartCurrency = null,
        merchant = "Bakery",
        card = null,
        transactionId = null,
        about = null,
        guessedAccount = null,
    )

    private fun simulationItem(simulationId: UUID, orderNum: Double = 0.0) = SimulationItemEntity(
        simulationId = simulationId,
        title = "Fuel",
        enabled = true,
        kind = SimulationItemEntity.Repeating,
        month = "2027-03",
        amount = 60.0,
        everyMonths = 1,
        orderNum = orderNum,
    )

    private fun quickAdd(accountId: UUID, toAccountId: UUID? = null, orderNum: Double = 0.0) = QuickAddEntity(
        type = if (toAccountId != null) TransactionType.TRANSFER else TransactionType.EXPENSE,
        accountId = accountId,
        amount = 2.2,
        toAccountId = toAccountId,
        orderNum = orderNum,
    )

    private fun tag(name: String) = TagEntity(UUID.randomUUID(), name, null, 0, null, 0.0, Now, false, Now)

    private fun transaction(
        title: String? = null,
        loanId: UUID? = null,
        loanRecordId: UUID? = null,
        recurringRuleId: UUID? = null,
        dateTime: Instant? = null,
        dueDate: Instant? = null,
    ) = TransactionEntity(
        accountId = Account,
        type = TransactionType.EXPENSE,
        amount = 10.0,
        title = title,
        dateTime = dateTime,
        dueDate = dueDate,
        recurringRuleId = recurringRuleId,
        loanId = loanId,
        loanRecordId = loanRecordId,
    )

    private fun rule(accountId: UUID) = PlannedPaymentRuleEntity(
        startDate = Now,
        intervalN = 1,
        intervalType = IntervalType.MONTH,
        oneTime = false,
        type = TransactionType.EXPENSE,
        accountId = accountId,
        amount = 10.0,
    )

    private companion object {
        val Account: UUID = UUID.randomUUID()
        val Other: UUID = UUID.randomUUID()
        val Now: Instant = Instant.parse("2026-11-08T10:00:00Z")
        val Later: Instant = Instant.parse("2026-11-20T10:00:00Z")
    }
}
