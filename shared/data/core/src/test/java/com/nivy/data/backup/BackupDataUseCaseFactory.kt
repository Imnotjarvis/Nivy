package com.nivy.data.backup

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.backup.fake.FakeBaseCurrencyOnRestore
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeAccountValueDao
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeCreditCardDao
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.fake.FakeKnownShopDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeQuickAddDao
import com.nivy.data.db.dao.fake.FakeSimulationDao
import com.nivy.data.db.dao.fake.FakeTagAssociationDao
import com.nivy.data.db.dao.fake.FakeTagDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.file.FileSystem
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.mockk.mockk
import kotlinx.serialization.json.Json

/**
 * A backup test's use case, on fakes unless a test hands it its own: kept apart from the tests, which it
 * would make too long a class.
 */
internal fun BackupTestSetup.newBackupDataUseCase(
    accountDao: FakeAccountDao = FakeAccountDao(),
    transactionDao: FakeTransactionDao = FakeTransactionDao(),
    plannedPaymentDao: FakePlannedPaymentDao = FakePlannedPaymentDao(),
    budgetDao: FakeBudgetDao = FakeBudgetDao(),
    appPreferences: AppPreferences = AppPreferences(InMemoryPreferencesDataStore()),
    loanDao: FakeLoanDao = FakeLoanDao(),
    loanRecordDao: LoanRecordDao = FakeLoanRecordDao(),
    tagDao: FakeTagDao = FakeTagDao(),
    tagAssociationDao: FakeTagAssociationDao = FakeTagAssociationDao(),
    creditCardDao: FakeCreditCardDao = FakeCreditCardDao(),
    accountValueDao: FakeAccountValueDao = FakeAccountValueDao(),
    exchangeRatesDao: FakeExchangeRatesDao = FakeExchangeRatesDao(),
    quickAddDao: FakeQuickAddDao = FakeQuickAddDao(),
    categoryDao: FakeCategoryDao = FakeCategoryDao(transactionDao, plannedPaymentDao, quickAddDao),
    simulationDao: FakeSimulationDao = FakeSimulationDao(),
    paymentSourceDao: FakePaymentSourceDao = FakePaymentSourceDao(),
    knownShopDao: FakeKnownShopDao = FakeKnownShopDao(),
    fileSystem: FileSystem = mockk(relaxed = true),
    json: Json = this.json,
    transaction: DatabaseTransaction = FakeDatabaseTransaction(),
): BackupDataUseCase {
    return BackupDataUseCase(
        accountDao = accountDao,
        budgetDao = budgetDao,
        categoryDao = categoryDao,
        loanRecordDao = loanRecordDao,
        loanDao = loanDao,
        plannedPaymentRuleDao = plannedPaymentDao,
        transactionDao = transactionDao,
        appPreferences = appPreferences,
        json = json,
        dispatchersProvider = TestDispatchersProvider,
        fileSystem = fileSystem,
        dataObserver = DataObserver(),
        tagDao = tagDao,
        tagAssociationDao = tagAssociationDao,
        creditCardDao = creditCardDao,
        accountValueDao = accountValueDao,
        exchangeRatesDao = exchangeRatesDao,
        transactionSources = TransactionSourcesInBackup(
            quickAddDao = quickAddDao,
            paymentSourceDao = paymentSourceDao,
            knownShopDao = knownShopDao,
            accountDao = accountDao,
        ),
        simulationDao = simulationDao,
        baseCurrency = FakeBaseCurrencyOnRestore(),
        transaction = transaction,
    )
}

/** The fakes have no transactions; the block simply runs. */
private class FakeDatabaseTransaction : DatabaseTransaction(mockk(), mockk()) {
    override suspend fun <R> run(block: suspend () -> R): R = block()
}
