package com.nivy.domain.usecase.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivy.base.TestDispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.insights.FakeKeyCipher
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.preferences.LegacySettingsMigration
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeleteAllDataUseCaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    // The database transaction's block runs as it is; deletes says, for each table's delete in
    // turn, whether it was made within one.
    private var inTransaction = false
    private val deletes = mutableListOf<Boolean>()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }
    private val dataStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(produceFile = { File(folder.root, "settings.preferences_pb") })
    }

    // What the settings still held as the weekly backup was turned off, which reads its folder there.
    private var settingsAsItGoesOff: Set<String>? = null
    private val weeklyBackup = mockk<WeeklyBackupUseCase> {
        coEvery { turnOff() } coAnswers {
            settingsAsItGoesOff = dataStore.data.first().asMap().keys.map { it.name }.toSet()
        }
    }

    private val cipher = FakeKeyCipher()
    private val insights by lazy { InsightsSettings(dataStore, cipher, TestDispatchersProvider) }

    private val useCase by lazy {
        DeleteAllDataUseCase(
            dispatchers = TestDispatchersProvider,
            dataObserver = DataObserver(),
            dataStore = dataStore,
            databaseTransaction = databaseTransaction,
            accountRepository = mockk<AccountRepository> { coEvery { deleteAll() } answers { delete() } },
            transactionRepository = mockk<TransactionRepository> { coEvery { deleteAll() } answers { delete() } },
            categoryRepository = mockk<CategoryRepository> { coEvery { deleteAll() } answers { delete() } },
            tagRepository = mockk<TagRepository> { coEvery { deleteAll() } answers { delete() } },
            creditCardRepository = mockk<CreditCardRepository> { coEvery { deleteAll() } answers { delete() } },
            accountValueRepository = mockk<AccountValueRepository> { coEvery { deleteAll() } answers { delete() } },
            exchangeRatesRepository = mockk<ExchangeRatesRepository> { coEvery { deleteAll() } answers { delete() } },
            plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository> {
                coEvery { deleteAll() } answers { delete() }
            },
            budgetRepository = mockk<BudgetRepository> { coEvery { deleteAll() } answers { delete() } },
            loanRepository = mockk<LoanRepository> { coEvery { deleteAll() } answers { delete() } },
            quickAddRepository = mockk<QuickAddRepository> { coEvery { deleteAll() } answers { delete() } },
            simulationRepository = mockk<SimulationRepository> { coEvery { deleteAll() } answers { delete() } },
            paymentNotificationRepository = mockk<PaymentNotificationRepository> {
                coEvery { deleteAll() } answers { delete() }
            },
            insightsSettings = insights,
            weeklyBackupUseCase = weeklyBackup,
        )
    }

    private fun delete() {
        deletes += inTransaction
    }

    @Test
    fun `every table is deleted in one database transaction`() = runTest {
        // when
        useCase()

        // then: all thirteen repositories' tables
        deletes shouldBe List(13) { true }
    }

    @Test
    fun `the settings are forgotten, but not that the old ones were copied`() = runTest {
        // given
        dataStore.edit { it[stringPreferencesKey("currency")] = "EUR" }

        // when
        useCase()

        // then
        dataStore.data.first().asMap() shouldBe mapOf(Pair(LegacySettingsMigration.Migrated, true))
    }

    @Test
    fun `what Insights keeps goes too, the OpenRouter key with the Keystore's key that sealed it`() = runTest {
        // given
        insights.saveKey("sk-or-v1-secret")
        insights.setModel("acme/fast-model")
        insights.saveAnswer(
            SavedAnswer(
                lines = listOf("Spending was highest in November"),
                question = null,
                period = "Last 12 months",
                grouping = "Month",
                askedAt = 0L,
                model = "acme/fast-model",
            )
        )

        // when
        useCase()

        // then
        dataStore.data.first().asMap() shouldBe mapOf(Pair(LegacySettingsMigration.Migrated, true))
        insights.keyAdded.first() shouldBe false
        insights.key() shouldBe null
        insights.model.first() shouldBe InsightsSettings.DefaultModel
        insights.lastAnswer.first() shouldBe null
        cipher.forgotten shouldBe 1
    }

    @Test
    fun `the weekly backup is turned off, while the settings still say which folder to give back`() = runTest {
        // given
        dataStore.edit { it[stringPreferencesKey("weekly_backup_folder")] = "content://folder" }

        // when
        useCase()

        // then
        settingsAsItGoesOff shouldBe setOf("weekly_backup_folder")
        dataStore.data.first().asMap() shouldBe mapOf(Pair(LegacySettingsMigration.Migrated, true))
    }
}
