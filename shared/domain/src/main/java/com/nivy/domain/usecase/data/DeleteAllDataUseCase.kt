package com.nivy.domain.usecase.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.insights.InsightsSettings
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
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Deletes everything the user stored: the database's rows, the settings in DataStore, and what
 * Insights keeps there, the OpenRouter key with the Keystore's key that sealed it. The weekly backup
 * goes off; the backups it saved stay in their folder, as those made by hand stay where they are.
 */
class DeleteAllDataUseCase @Inject constructor(
    private val dispatchers: DispatchersProvider,
    private val dataObserver: DataObserver,
    private val dataStore: DataStore<Preferences>,
    private val databaseTransaction: DatabaseTransaction,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val creditCardRepository: CreditCardRepository,
    private val accountValueRepository: AccountValueRepository,
    private val exchangeRatesRepository: ExchangeRatesRepository,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val quickAddRepository: QuickAddRepository,
    private val simulationRepository: SimulationRepository,
    private val paymentNotificationRepository: PaymentNotificationRepository,
    private val insightsSettings: InsightsSettings,
    private val weeklyBackupUseCase: WeeklyBackupUseCase,
) {
    suspend operator fun invoke() {
        withContext(dispatchers.io) {
            // One database transaction: cut short, nothing is deleted. The repositories also drop
            // what they cache.
            databaseTransaction.run {
                accountRepository.deleteAll()
                transactionRepository.deleteAll()
                categoryRepository.deleteAll()
                tagRepository.deleteAll()
                creditCardRepository.deleteAll()
                accountValueRepository.deleteAll()
                exchangeRatesRepository.deleteAll()
                plannedPaymentRuleRepository.deleteAll()
                budgetRepository.deleteAll()
                loanRepository.deleteAll()
                quickAddRepository.deleteAll()
                simulationRepository.deleteAll()
                paymentNotificationRepository.deleteAll()
            }
            // Before the settings, which say what folder to give back.
            weeklyBackupUseCase.turnOff()
            // also forgets the settings in AppPreferences, but not that the old ones were copied:
            // they aren't to come back
            dataStore.edit {
                it.clear()
                it[LegacySettingsMigration.Migrated] = true
            }
            insightsSettings.clear()
        }
        dataObserver.post(DataWriteEvent.AllDataChange)
    }
}
