package com.nivy.data.backup

import android.net.Uri
import arrow.core.getOrElse
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.AccountDao
import com.nivy.data.db.dao.AccountValueDao
import com.nivy.data.db.dao.BudgetDao
import com.nivy.data.db.dao.CategoryDao
import com.nivy.data.db.dao.CreditCardDao
import com.nivy.data.db.dao.ExchangeRatesDao
import com.nivy.data.db.dao.LoanDao
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.db.dao.PlannedPaymentRuleDao
import com.nivy.data.db.dao.SimulationDao
import com.nivy.data.db.dao.TagAssociationDao
import com.nivy.data.db.dao.TagDao
import com.nivy.data.db.dao.TransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.PlannedPaymentRuleEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.db.hasCurrency
import com.nivy.data.db.keepTransfersOfDeletedAccounts
import com.nivy.data.file.FileSystem
import com.nivy.data.model.CategoryId
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.BucketsSettings
import com.nivy.data.preferences.yearMonthOrNull
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

// How far the backup import is (0 to 1) after each of its stages.
private object ImportProgress {
    const val UNZIPPED = 0.1
    const val PARSED = 0.4
    const val TRANSACTIONS_SAVED = 0.6
    const val BUDGETS_AND_CATEGORIES_SAVED = 0.7
    const val LOANS_SAVED = 0.8
    const val EVERYTHING_SAVED = 0.9
}

class BackupDataUseCase @Inject constructor(
    private val accountDao: AccountDao,
    private val budgetDao: BudgetDao,
    private val categoryDao: CategoryDao,
    private val loanRecordDao: LoanRecordDao,
    private val loanDao: LoanDao,
    private val plannedPaymentRuleDao: PlannedPaymentRuleDao,
    private val transactionDao: TransactionDao,
    private val appPreferences: AppPreferences,
    private val json: Json,
    private val dispatchersProvider: DispatchersProvider,
    private val fileSystem: FileSystem,
    private val dataObserver: DataObserver,
    private val tagDao: TagDao,
    private val tagAssociationDao: TagAssociationDao,
    private val creditCardDao: CreditCardDao,
    private val accountValueDao: AccountValueDao,
    private val exchangeRatesDao: ExchangeRatesDao,
    private val transactionSources: TransactionSourcesInBackup,
    private val simulationDao: SimulationDao,
    private val baseCurrency: BaseCurrencyOnRestore,
    private val transaction: DatabaseTransaction,
) {
    suspend fun exportToFile(
        zipFileUri: Uri
    ) {
        val jsonString = generateJsonBackup()
        // With a number of its own, so that two backups unzipped into the same folder both stay.
        fileSystem.writeZip(zipFileUri, name = "data${System.currentTimeMillis()}.json", text = jsonString)
    }

    suspend fun generateJsonBackup(): String = withContext(dispatchersProvider.io) {
        // The wallet as it is at one moment: what's saved meanwhile waits until it's read, and no longer.
        val completeData = transaction.run {
            NivyCompleteData(
                accounts = accountDao.findAll(),
                budgets = budgetDao.findAll(),
                categories = categoryDao.findAll(),
                loanRecords = loanRecordDao.findAll(),
                loans = loanDao.findAll(),
                plannedPaymentRules = plannedPaymentRuleDao.findAll(),
                settings = listOfNotNull(
                    appPreferences.settings()?.let {
                        SettingsBackup(
                            theme = it.theme,
                            currency = it.baseCurrency,
                            bufferAmount = it.bufferAmount,
                            name = "",
                        )
                    }
                ),
                transactions = transactionDao.findAll(),
                sharedPrefs = getSharedPrefsData(),
                tags = tagDao.findAll(),
                tagAssociations = tagAssociationDao.findAll(),
                creditCards = creditCardDao.findAll(),
                accountValues = accountValueDao.findAll(),
                exchangeRates = exchangeRatesDao.findAllManuallyOverridden(),
                quickAdds = transactionSources.quickAdds(),
                simulations = simulationDao.findAll(),
                simulationItems = simulationDao.findAllItems(),
                paymentSources = transactionSources.paymentSources(),
                knownShops = transactionSources.knownShops(),
            )
        }
        json.encodeToString(completeData)
    }

    // The settings as text, and the buckets' salary, share set aside (none when it's set aside as an
    // amount) and month the spending money carries over from (none when it's off): SettingsBackup
    // stays as older versions read it.
    private suspend fun getSharedPrefsData(): HashMap<String, String> =
        HashMap(SettingsInBackup(appPreferences).current()).apply {
            val buckets = appPreferences.buckets()
            put(AppPreferences.BackupSalary, buckets.salary.toString())
            put(AppPreferences.BackupSalaryFromIncome, buckets.fromIncome.toString())
            buckets.share?.let { put(AppPreferences.BackupSetAsideShare, it.toString()) }
            buckets.carrySince?.let { put(AppPreferences.BackupCarrySince, it.toString()) }
        }

    // Whatever fails is the result's error, shown to the user.
    @Suppress("TooGenericExceptionCaught")
    suspend fun importBackupFile(
        backupFileUri: Uri,
        onProgress: suspend (progressPercent: Double) -> Unit
    ): ImportResult = withContext(dispatchersProvider.io) {
        try {
            // A zip with the JSON inside, or the JSON itself; a file either refuses or can't be
            // read says why.
            val jsonString = if (fileSystem.isZip(backupFileUri)) {
                fileSystem.readZip(backupFileUri).also { onProgress(ImportProgress.UNZIPPED) }
            } else {
                fileSystem.read(backupFileUri, Charsets.UTF_16).getOrElse { throw it }
            }

            importJson(jsonString, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The wallet is as it was: the import's writes are one transaction, and its settings are put back.
            Timber.e(e, "Import failed")
            ImportResult(
                rowsFound = 0,
                transactionsImported = 0,
                accountsImported = 0,
                categoriesImported = 0,
                failedRows = persistentListOf(),
                error = e.message ?: e.javaClass.simpleName,
            )
        } finally {
            // Whatever happened, what's in memory may not match the database any more: also when it's
            // stopped, as what was being saved then can be in.
            withContext(NonCancellable) { dataObserver.post(DataWriteEvent.AllDataChange) }
        }
    }

    suspend fun importJson(
        jsonString: String,
        onProgress: suspend (Double) -> Unit = {},
    ): ImportResult {
        val (backup, text) = onExistingAccountsAndCategories(jsonString)
        // Older versions marked rows as deleted, for cloud sync, instead of deleting them, and
        // their backups still carry those rows. They stay out: nothing should come back to life.
        val completeData = backup.withoutSoftDeletedRows()
            // Read again only for a backup without cards of its own: it may hold them the old way.
            .withLegacyCards { json.decodeFromString<LegacyCardAccounts>(text).accounts }

        onProgress(ImportProgress.PARSED)
        val missingRate = baseCurrency.changeTo(completeData) { rate ->
            insertDataToDb(completeData = completeData, onProgress = onProgress)
            applySettings(completeData, rate)
        }
        onProgress(1.0)

        return ImportResult(
            rowsFound = completeData.transactions.size,
            transactionsImported = completeData.transactions.size,
            accountsImported = completeData.accounts.size,
            categoriesImported = completeData.categories.size,
            failedRows = persistentListOf(),
            missingRate = missingRate,
        )
    }

    // isDeleted is deprecated so nothing new reads it; this is the one place that has to.
    @Suppress("DEPRECATION")
    private fun NivyCompleteData.withoutSoftDeletedRows() = copy(
        accounts = accounts.filterNot { it.isDeleted },
        budgets = budgets.filterNot { it.isDeleted },
        categories = categories.filterNot { it.isDeleted },
        loanRecords = loanRecords.filterNot { it.isDeleted },
        loans = loans.filterNot { it.isDeleted },
        plannedPaymentRules = plannedPaymentRules.filterNot { it.isDeleted },
        transactions = transactions.filterNot { it.isDeleted },
        tags = tags.filterNot { it.isDeleted },
        tagAssociations = tagAssociations.filterNot { it.isDeleted },
    )

    /**
     * The backup, with the text it was decoded from. An account or a category named like an
     * existing one lands on it: its id is replaced in the text itself, so that whatever holds the
     * id follows (a card made from an old card account has its account's id), and the text is
     * decoded again. With no such name, as in every restore into an empty wallet, the backup is
     * decoded once.
     */
    private suspend fun onExistingAccountsAndCategories(jsonString: String): Pair<NivyCompleteData, String> {
        val backup = json.decodeFromString<NivyCompleteData>(jsonString)
        // Without the deleted rows: one's name isn't another's, nor is what was of it the existing one's.
        val pairs = getReplacementPairs(backup.withoutSoftDeletedRows())
        if (pairs.isEmpty()) return backup to jsonString
        val onExisting = pairs.fold(jsonString) { acc, (backupId, existingId) ->
            acc.replace(backupId.toString(), existingId.toString())
        }
        return json.decodeFromString<NivyCompleteData>(onExisting) to onExisting
    }

    /** Every write in one transaction: a failure anywhere leaves the wallet as it was. */
    private suspend fun insertDataToDb(
        completeData: NivyCompleteData,
        onProgress: suspend (progressPercent: Double) -> Unit = {}
    ) {
        transaction.run {
            // Before the backup's payments join those here.
            val plannedPaymentRules = inPlaceOfThoseHere(completeData)
            transactionDao.saveMany(completeData.transactions)
            onProgress(ImportProgress.TRANSACTIONS_SAVED)

            // An account the backup holds without a currency takes the backup's base currency, as
            // the app that wrote it showed it, not whatever the base currency is when it's read.
            val currency = completeData.settings.firstOrNull()?.currency ?: appPreferences.baseCurrency()
            accountDao.saveMany(completeData.accounts.map { it.withCurrency(currency) })
            categoryDao.saveMany(completeData.categories)
            val categories = categoryDao.findAll().mapTo(mutableSetOf()) { CategoryId(it.id) }
            budgetDao.saveMany(completeData.budgets.withoutMissing(categories))
            onProgress(ImportProgress.BUDGETS_AND_CATEGORIES_SAVED)

            loanDao.saveMany(completeData.loans)
            loanRecordDao.saveMany(completeData.loanRecords)
            onProgress(ImportProgress.LOANS_SAVED)

            tagDao.save(completeData.tags)
            tagAssociationDao.save(completeData.tagAssociations)
            // Backups from before a deleted transaction took its tags' links with it still carry them.
            tagAssociationDao.deleteLinksOfDeletedTransactions()
            plannedPaymentRuleDao.saveMany(plannedPaymentRules)
            creditCardDao.saveMany(completeData.creditCards)
            accountValueDao.saveMany(completeData.accountValues)
            exchangeRatesDao.saveMany(completeData.exchangeRates)
            transactionSources.restore(completeData)
            simulationDao.saveMany(completeData.simulations)
            simulationDao.saveItems(completeData.simulationItems)
            // Backups from before deleting an account kept its transfers still carry the ones
            // left behind: they're kept as the database keeps them.
            keepTransfersOfDeletedAccounts(accountDao, transactionDao)
            // Ivy Wallet deleted a category alone, and its backups still name it where it was used.
            categoryDao.uncategorizeMissing()
            onProgress(ImportProgress.EVERYTHING_SAVED)
        }
    }

    /**
     * The backup's planned payments, each taking the place of the one here, with the last date it has
     * planned, in the backup or here: the payments planned here since the backup stay, and aren't to be
     * planned again. Without that date, as in a backup from before it was kept, it's the latest of its
     * payments, as the database migration has it. Those still to pay are as the backup's plan has them, but
     * for what was changed on them by hand ([onBackupPlan]).
     *
     * One whose dates were changed here since is back on the backup's: its payments still to pay go, as
     * they do when its dates are changed in the app, and the backup has its own.
     */
    private suspend fun inPlaceOfThoseHere(backup: NivyCompleteData): List<PlannedPaymentRuleEntity> {
        val payments = backup.transactions.groupBy { it.recurringRuleId }
        val currencies = accountDao.findAll().associate { it.id to it.currency }
        return backup.plannedPaymentRules.map { rule ->
            val here = plannedPaymentRuleDao.findById(rule.id)
            val changed = here != null && here.dates() != rule.dates()
            if (changed) {
                transactionDao.deletedByRecurringRuleIdAndNoDateTime(rule.id)
            } else if (here != null) {
                bringOntoBackup(rule, here, payments[rule.id].orEmpty(), currencies)
            }
            if (rule.oneTime) return@map rule
            val inBackup = rule.plannedUntil ?: payments[rule.id]?.latestDueDate()
            val plannedHere = here?.plannedUntil?.takeUnless { changed }
                ?: transactionDao.findAllByRecurringRuleId(rule.id).latestDueDate()
            rule.copy(plannedUntil = listOfNotNull(inBackup, plannedHere).maxOrNull())
        }
    }

    // The payments still to pay of the plan [here], as the backup's [rule] has them. One planned again since, as
    // when the plan's dates were changed and changed back, has another id in the backup, which brings its own: it goes.
    private suspend fun bringOntoBackup(
        rule: PlannedPaymentRuleEntity,
        here: PlannedPaymentRuleEntity,
        inBackup: List<TransactionEntity>,
        currencies: Map<UUID, String?>,
    ) {
        val payments = transactionDao.findAllByRecurringRuleId(rule.id)
        val ids = payments.mapTo(HashSet()) { it.id }
        val comingBack = inBackup.filter { it.id !in ids }.mapTo(HashSet()) { it.plannedFor() }
        val (again, since) = payments.filter { it.dateTime == null }.partition { it.dueDate in comingBack }
        again.forEach { transactionDao.deleteById(it.id) }
        val due = inBackup.filter { it.dateTime == null }
        transactionDao.saveMany(since.map { it.onBackupPlan(rule, here, planned = due, currencies) })
    }

    // What the days a plan's payments fall on come from.
    private fun PlannedPaymentRuleEntity.dates(): List<Any?> =
        listOf(startDate, intervalN, intervalType, oneTime, endDate)

    // A paid one keeps the date it was planned for.
    private fun TransactionEntity.plannedFor(): Instant? = paidForDateTime ?: dueDate ?: dateTime

    private fun List<TransactionEntity>.latestDueDate(): Instant? = mapNotNull { it.plannedFor() }.maxOrNull()

    private fun AccountEntity.withCurrency(currency: String?): AccountEntity =
        if (currency == null || hasCurrency()) this else copy(currency = currency)

    /**
     * The settings a backup carries, applied once its data is in. The wallet's own salary, which stays when the
     * backup has none, follows the base currency at [rate].
     */
    private suspend fun applySettings(completeData: NivyCompleteData, rate: Double) {
        val backupPrefs = completeData.sharedPrefs
        SettingsInBackup(appPreferences).restore(backupPrefs)
        // The base currency after them: with one that can't be saved, the amounts are still in the one before.
        completeData.settings.firstOrNull()?.let {
            appPreferences.setBaseCurrency(it.currency, rate)
            appPreferences.saveSettings(
                AppSettings(
                    theme = it.theme,
                    baseCurrency = it.currency,
                    bufferAmount = it.bufferAmount,
                )
            )
        }

        // The buckets come with their salary; the amount set aside is the backup's buffer amount,
        // and without a share it was set as that amount. A salary that isn't an amount, or a share
        // that isn't one, as only a file made by hand carries, brings no buckets. A backup made
        // before the salary could be each month's income has a fixed one; one without a month to
        // carry over from, or with one that isn't a month, carries nothing over.
        val salary = backupPrefs[AppPreferences.BackupSalary]?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        val share = backupPrefs[AppPreferences.BackupSetAsideShare]?.let { it.toDoubleOrNull() ?: Double.NaN }
        if (salary != null && (share == null || share in 0.0..1.0)) {
            appPreferences.setBuckets(
                BucketsSettings(
                    salary = salary,
                    setAside = completeData.settings.firstOrNull()?.bufferAmount ?: appPreferences.buckets().setAside,
                    share = share,
                    fromIncome = backupPrefs[AppPreferences.BackupSalaryFromIncome]?.toBooleanStrictOrNull() ?: false,
                    carrySince = backupPrefs[AppPreferences.BackupCarrySince]?.let(::yearMonthOrNull),
                )
            )
        }
    }

    /**
     * Pairs each account and category in the backup with the existing one of the same name, so
     * that the backup's rows, and every transaction pointing at them, land on the existing row
     * instead of adding a duplicate. A name that occurs more than once on either side is left
     * alone: those are distinct rows, whether in the backup or in the wallet. So is one of a row
     * that both sides have by its id: that's the row it lands on, however either was renamed.
     * Accounts pair only in the same currency.
     *
     * Returns (id in the backup, id it is replaced with).
     */
    private suspend fun getReplacementPairs(
        completeData: NivyCompleteData
    ): List<Pair<UUID, UUID>> = withContext(dispatchersProvider.io) {
        val existingAccounts = accountDao.findAll()
        val existingCategories = categoryDao.findAll()
        val existingIds = (existingAccounts.map { it.id } + existingCategories.map { it.id }).toSet()
        val backupIds = (completeData.accounts.map { it.id } + completeData.categories.map { it.id }).toSet()

        val accountsByName = existingAccounts.uniqueBy { it.name }
        val accounts = completeData.accounts.uniqueBy { it.name }.values.mapNotNull { backup ->
            accountsByName[backup.name]?.takeIf { it.currency == backup.currency }?.let { backup.id to it.id }
        }
        val categoriesByName = existingCategories.uniqueBy { it.name }
        val categories = completeData.categories.uniqueBy { it.name }.values.mapNotNull { backup ->
            categoriesByName[backup.name]?.let { backup.id to it.id }
        }
        (accounts + categories).filter { (backupId, existingId) ->
            backupId !in existingIds && existingId !in backupIds
        }
    }

    /** The rows whose key no other row shares, by that key. */
    private fun <T> List<T>.uniqueBy(key: (T) -> String): Map<String, T> =
        groupBy(key).filterValues { it.size == 1 }.mapValues { it.value.single() }
}
