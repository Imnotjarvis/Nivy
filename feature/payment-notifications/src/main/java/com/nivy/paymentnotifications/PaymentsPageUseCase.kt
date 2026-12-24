package com.nivy.paymentnotifications

import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.pickable
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.notification.PaymentNotificationListUseCase
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.notification.PaymentSource
import com.nivy.domain.notification.PaymentSourcesUseCase
import com.nivy.wallet.ui.edit.core.accountChoices
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Reads how the payments from notifications are set up, and what came of them. */
class PaymentsPageUseCase @Inject constructor(
    private val paymentSourcesUseCase: PaymentSourcesUseCase,
    private val paymentNotificationListUseCase: PaymentNotificationListUseCase,
    private val paymentReader: PaymentReader,
    private val appPreferences: AppPreferences,
    private val accountRepository: AccountRepository,
    private val creditCardRepository: CreditCardRepository,
    private val currencyRepository: CurrencyRepository,
    private val phonePages: PhonePages,
    private val dispatchers: DispatchersProvider,
) {
    /** The page as it is now, without what takes longer: whether it listens, and what the accounts hold. */
    suspend fun load(): PaymentsPage = withContext(dispatchers.default) {
        val sources = paymentSourcesUseCase.load()
        if (sources.isEmpty()) PaymentsPage.FirstTime else setUp(sources)
    }

    private suspend fun setUp(sources: List<PaymentSource>): PaymentsPage.SetUp {
        val payments = paymentNotificationListUseCase.load()
        val accounts = accountRepository.findAll().toChoose(sources.map { it.paidFrom?.account?.id })
        return PaymentsPage.SetUp(
            on = appPreferences.paymentsFromNotifications.first(),
            access = paymentReader.allowed(),
            listening = null,
            heardAt = appPreferences.paymentsHeardAt(),
            // On only while Android lets it: a switch that's on says that it does.
            tellEachTime = appPreferences.tellPayments() && phonePages.canNotify(),
            tryIt = null,
            added = payments.added.size,
            notAdded = payments.notAdded.size,
            // Two rows of one source would be one key in the list.
            sources = sources.map { it.toRow() }.distinctBy { it.source }.toImmutableList(),
            samsung = phonePages.samsung,
            fromFile = phonePages.fromFile,
            accounts = accountChoices(
                accounts = accounts,
                balances = emptyMap(),
                creditCards = creditCardRepository.findAll(),
                type = TransactionType.EXPENSE,
            ),
            baseCurrency = currencyRepository.getBaseCurrency().code,
        )
    }

    // An archived account isn't there to choose, unless something is paid from it, or every one is archived.
    private fun List<Account>.toChoose(chosen: List<AccountId?>): List<Account> =
        if (pickable().isEmpty()) this else pickable(chosen)

    private fun PaymentSource.toRow() = PaysFromRow(
        source = card?.let(SourceId::Card) ?: SourceId.App(packageName),
        app = name,
        card = card,
        account = paidFrom?.account,
        creditCard = paidFrom?.creditCard,
    )
}
