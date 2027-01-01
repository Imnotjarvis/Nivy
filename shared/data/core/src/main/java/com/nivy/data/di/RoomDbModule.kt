package com.nivy.data.di

import android.content.Context
import com.nivy.data.db.NivyRoomDatabase
import com.nivy.data.db.dao.AccountDao
import com.nivy.data.db.dao.BudgetDao
import com.nivy.data.db.dao.CategoryDao
import com.nivy.data.db.dao.AccountValueDao
import com.nivy.data.db.dao.CreditCardDao
import com.nivy.data.db.dao.ExchangeRatesDao
import com.nivy.data.db.dao.KnownShopDao
import com.nivy.data.db.dao.LoanDao
import com.nivy.data.db.dao.LoanRecordDao
import com.nivy.data.db.dao.PaymentNotificationDao
import com.nivy.data.db.dao.PaymentSourceDao
import com.nivy.data.db.dao.PlannedPaymentRuleDao
import com.nivy.data.db.dao.QuickAddDao
import com.nivy.data.db.dao.SimulationDao
import com.nivy.data.db.dao.TagAssociationDao
import com.nivy.data.db.dao.TagDao
import com.nivy.data.db.dao.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RoomDbModule {

    @Provides
    @Singleton
    fun provideNivyRoomDatabase(
        @ApplicationContext appContext: Context,
    ): NivyRoomDatabase {
        return NivyRoomDatabase.create(
            applicationContext = appContext,
        )
    }

    @Provides
    fun provideAccountDao(db: NivyRoomDatabase): AccountDao {
        return db.accountDao
    }

    @Provides
    fun provideTransactionDao(db: NivyRoomDatabase): TransactionDao {
        return db.transactionDao
    }

    @Provides
    fun provideCategoryDao(db: NivyRoomDatabase): CategoryDao {
        return db.categoryDao
    }

    @Provides
    fun provideBudgetDao(db: NivyRoomDatabase): BudgetDao {
        return db.budgetDao
    }

    @Provides
    fun provideLoanDao(db: NivyRoomDatabase): LoanDao {
        return db.loanDao
    }

    @Provides
    fun provideLoanRecordDao(db: NivyRoomDatabase): LoanRecordDao {
        return db.loanRecordDao
    }

    @Provides
    fun providePlannedPaymentRuleDao(db: NivyRoomDatabase): PlannedPaymentRuleDao {
        return db.plannedPaymentRuleDao
    }

    @Provides
    fun provideQuickAddDao(db: NivyRoomDatabase): QuickAddDao {
        return db.quickAddDao
    }

    @Provides
    fun provideSimulationDao(db: NivyRoomDatabase): SimulationDao {
        return db.simulationDao
    }

    @Provides
    fun providePaymentNotificationDao(db: NivyRoomDatabase): PaymentNotificationDao {
        return db.paymentNotificationDao
    }

    @Provides
    fun providePaymentSourceDao(db: NivyRoomDatabase): PaymentSourceDao {
        return db.paymentSourceDao
    }

    @Provides
    fun provideKnownShopDao(db: NivyRoomDatabase): KnownShopDao {
        return db.knownShopDao
    }

    @Provides
    fun provideTagDao(db: NivyRoomDatabase): TagDao {
        return db.tagDao
    }

    @Provides
    fun provideTagAssociationDao(db: NivyRoomDatabase): TagAssociationDao {
        return db.tagAssociationDao
    }

    @Provides
    fun provideCreditCardDao(db: NivyRoomDatabase): CreditCardDao {
        return db.creditCardDao
    }

    @Provides
    fun provideAccountValueDao(db: NivyRoomDatabase): AccountValueDao {
        return db.accountValueDao
    }

    @Provides
    fun provideExchangeRatesDao(
        roomDatabase: NivyRoomDatabase
    ): ExchangeRatesDao {
        return roomDatabase.exchangeRatesDao
    }
}
