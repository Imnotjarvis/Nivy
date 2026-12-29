package com.nivy.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nivy.data.db.dao.read.AccountDao
import com.nivy.data.db.dao.read.BudgetDao
import com.nivy.data.db.dao.read.CategoryDao
import com.nivy.data.db.dao.read.AccountValueDao
import com.nivy.data.db.dao.read.CreditCardDao
import com.nivy.data.db.dao.read.ExchangeRatesDao
import com.nivy.data.db.dao.read.KnownShopDao
import com.nivy.data.db.dao.read.LoanDao
import com.nivy.data.db.dao.read.LoanRecordDao
import com.nivy.data.db.dao.read.PaymentNotificationDao
import com.nivy.data.db.dao.read.PaymentSourceDao
import com.nivy.data.db.dao.read.PlannedPaymentRuleDao
import com.nivy.data.db.dao.read.QuickAddDao
import com.nivy.data.db.dao.read.SimulationDao
import com.nivy.data.db.dao.read.TagAssociationDao
import com.nivy.data.db.dao.read.TagDao
import com.nivy.data.db.dao.read.TransactionDao
import com.nivy.data.db.dao.write.WriteAccountDao
import com.nivy.data.db.dao.write.WriteBudgetDao
import com.nivy.data.db.dao.write.WriteCategoryDao
import com.nivy.data.db.dao.write.WriteAccountValueDao
import com.nivy.data.db.dao.write.WriteCreditCardDao
import com.nivy.data.db.dao.write.WriteExchangeRatesDao
import com.nivy.data.db.dao.write.WriteKnownShopDao
import com.nivy.data.db.dao.write.WriteLoanDao
import com.nivy.data.db.dao.write.WriteLoanRecordDao
import com.nivy.data.db.dao.write.WritePaymentNotificationDao
import com.nivy.data.db.dao.write.WritePaymentSourceDao
import com.nivy.data.db.dao.write.WritePlannedPaymentRuleDao
import com.nivy.data.db.dao.write.WriteQuickAddDao
import com.nivy.data.db.dao.write.WriteSimulationDao
import com.nivy.data.db.dao.write.WriteTagAssociationDao
import com.nivy.data.db.dao.write.WriteTagDao
import com.nivy.data.db.dao.write.WriteTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.AccountValueEntity
import com.nivy.data.db.entity.CreditCardEntity
import com.nivy.data.db.entity.ExchangeRateEntity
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
import com.nivy.data.db.migration.Migration130to131_DropUsers
import com.nivy.data.db.migration.Migration131to132_DeleteSoftDeleted
import com.nivy.data.db.migration.Migration135to136_CreditCards

@Database(
    entities = [
        AccountEntity::class, TransactionEntity::class, CategoryEntity::class,
        PlannedPaymentRuleEntity::class, ExchangeRateEntity::class, BudgetEntity::class,
        LoanEntity::class, LoanRecordEntity::class, TagEntity::class, TagAssociationEntity::class,
        CreditCardEntity::class, AccountValueEntity::class, QuickAddEntity::class,
        SimulationEntity::class, SimulationItemEntity::class,
        PaymentNotificationEntity::class, PaymentSourceEntity::class, KnownShopEntity::class,
    ],
    autoMigrations = [
        // 133: indices on transactions (TransactionEntity).
        AutoMigration(from = 132, to = 133),
        // 134: account type, archived, credit limit and charge day; transaction purchase date.
        AutoMigration(from = 133, to = 134),
        // 135: credit card statement closing day; the months a transaction's charge was moved.
        AutoMigration(from = 134, to = 135),
        // 137: the values entered for investment accounts.
        AutoMigration(from = 136, to = 137),
        // 138: a planned transfer's destination account; a repeating plan's end date.
        AutoMigration(from = 137, to = 138),
        // 139: quick adds, the transactions kept to add again in one tap.
        AutoMigration(from = 138, to = 139),
        // 140: the payment notifications read, and the apps and cards their money comes from.
        AutoMigration(from = 139, to = 140),
        // 141: those two tables go again, until 146: they kept the notifications' text.
        AutoMigration(from = 140, to = 141, spec = NivyRoomDatabase.DropPaymentNotifications::class),
        // 142: simulations, the expenses and incomes tried on the months ahead.
        AutoMigration(from = 141, to = 142),
        // 143: planned payments added on their own when they come due.
        AutoMigration(from = 142, to = 143),
        // 144: transactions left out of the statistics.
        AutoMigration(from = 143, to = 144),
        // 145: the last date each repeating plan has planned a payment for.
        AutoMigration(from = 144, to = 145, spec = NivyRoomDatabase.PlannedUntil::class),
        // 146: the payments read from notifications, without their text, the apps and cards they're paid from,
        // and the shops they're from.
        AutoMigration(from = 145, to = 146),
        // 147: whether a payment read from a notification was with a credit card or a debit one, and the account
        // and the credit card Nivy put it on.
        AutoMigration(from = 146, to = 147),
    ],
    version = 147,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class NivyRoomDatabase : RoomDatabase() {
    abstract val accountDao: AccountDao
    abstract val transactionDao: TransactionDao
    abstract val categoryDao: CategoryDao
    abstract val budgetDao: BudgetDao
    abstract val plannedPaymentRuleDao: PlannedPaymentRuleDao
    abstract val exchangeRatesDao: ExchangeRatesDao
    abstract val loanDao: LoanDao
    abstract val loanRecordDao: LoanRecordDao
    abstract val tagDao: TagDao
    abstract val tagAssociationDao: TagAssociationDao
    abstract val creditCardDao: CreditCardDao
    abstract val accountValueDao: AccountValueDao
    abstract val quickAddDao: QuickAddDao
    abstract val simulationDao: SimulationDao
    abstract val paymentNotificationDao: PaymentNotificationDao
    abstract val paymentSourceDao: PaymentSourceDao
    abstract val knownShopDao: KnownShopDao

    abstract val writeAccountDao: WriteAccountDao
    abstract val writeTransactionDao: WriteTransactionDao
    abstract val writeCategoryDao: WriteCategoryDao
    abstract val writeBudgetDao: WriteBudgetDao
    abstract val writePlannedPaymentRuleDao: WritePlannedPaymentRuleDao
    abstract val writeExchangeRatesDao: WriteExchangeRatesDao
    abstract val writeLoanDao: WriteLoanDao
    abstract val writeLoanRecordDao: WriteLoanRecordDao
    abstract val writeTagDao: WriteTagDao
    abstract val writeTagAssociationDao: WriteTagAssociationDao
    abstract val writeCreditCardDao: WriteCreditCardDao
    abstract val writeAccountValueDao: WriteAccountValueDao
    abstract val writeQuickAddDao: WriteQuickAddDao
    abstract val writeSimulationDao: WriteSimulationDao
    abstract val writePaymentNotificationDao: WritePaymentNotificationDao
    abstract val writePaymentSourceDao: WritePaymentSourceDao
    abstract val writeKnownShopDao: WriteKnownShopDao

    companion object {
        const val DB_NAME = "ivywallet.db"

        // From version 130, the one Nivy's first release had: see docs/database.md.
        fun migrations() = arrayOf(
            Migration130to131_DropUsers(),
            Migration131to132_DeleteSoftDeleted(),
            Migration135to136_CreditCards(),
        )

        @Suppress("SpreadOperator")
        fun create(applicationContext: Context): NivyRoomDatabase {
            return Room
                .databaseBuilder(
                    applicationContext,
                    NivyRoomDatabase::class.java,
                    DB_NAME
                )
                .addMigrations(*migrations())
                // Room would give a phone with little memory one connection. A transaction that holds it could
                // wait for good: for the accounts' memo, held by a read that waits for the connection.
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }

    @DeleteTable(tableName = "payment_notifications")
    @DeleteTable(tableName = "payment_sources")
    class DropPaymentNotifications : AutoMigrationSpec

    /** The plans from before it was kept have planned up to the latest of their payments. */
    class PlannedUntil : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                UPDATE planned_payment_rules SET plannedUntil = (
                    SELECT MAX(COALESCE(paidForDateTime, dueDate, dateTime)) FROM transactions
                    WHERE recurringRuleId = planned_payment_rules.id
                ) WHERE oneTime = 0
                """.trimIndent()
            )
        }
    }
}
