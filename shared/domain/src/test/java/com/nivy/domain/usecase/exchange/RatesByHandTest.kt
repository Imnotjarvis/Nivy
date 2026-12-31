package com.nivy.domain.usecase.exchange

import android.database.sqlite.SQLiteFullException
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.write.WriteExchangeRatesDao
import com.nivy.data.db.entity.ExchangeRateEntity
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.remote.RemoteExchangeRatesDataSource
import com.nivy.data.remote.responses.ExchangeRatesResponse
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.mapper.ExchangeRateMapper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/**
 * The rates set by hand when the base currency changes, in a wallet in euros without amounts of its own, where
 * the market says 1 EUR = 2 USD = 0.5 GBP = 160 JPY: the real use cases over an in-memory DAO.
 */
class RatesByHandTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore()).also {
        runBlocking { it.setBaseCurrency("EUR") }
    }
    private val currencies = CurrencyRepository(preferences, TestDispatchersProvider)
    private val dao = FakeExchangeRatesDao()

    // Whether the phone has no room for the rates of a download.
    private var full = false
    private val writeDao = object : WriteExchangeRatesDao by dao {
        override suspend fun saveMany(value: List<ExchangeRateEntity>) {
            if (full) throw SQLiteFullException("database or disk is full")
            dao.saveMany(value)
        }
    }

    private var download: Either<String, ExchangeRatesResponse> =
        ExchangeRatesResponse(mapOf("eur" to 1.0, "usd" to 2.0, "gbp" to 0.5, "jpy" to 160.0)).right()
    private val repository = ExchangeRatesRepository(
        mapper = ExchangeRateMapper(),
        exchangeRatesDao = dao,
        writeExchangeRatesDao = writeDao,
        remoteExchangeRatesDataSource = mockk<RemoteExchangeRatesDataSource> {
            coEvery { fetchEurExchangeRates() } answers { download }
        },
        dispatchers = TestDispatchersProvider,
    )
    private val syncExchangeRates = SyncExchangeRatesUseCase(
        repository = repository,
        appPreferences = preferences,
        timeProvider = mockk<TimeProvider> { every { utcNow() } returns Instant.parse("2026-11-11T10:00:00Z") },
        dataObserver = DataObserver(),
    )
    private val amounts = BaseCurrencyAmountsUseCase(
        currencyRepository = currencies,
        exchangeUseCase = ExchangeUseCase(repository, currencies),
        exchangeRatesRepository = repository,
        syncExchangeRatesUseCase = syncExchangeRates,
        appPreferences = preferences,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns emptyList() },
        budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true) { coEvery { findAll() } returns emptyList() },
        loanRepository = mockk<LoanRepository> { coEvery { findAll() } returns emptyList() },
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
        dataObserver = DataObserver(),
    )

    @Test
    fun `the rates set by hand carry over to a new base currency, and a download leaves them`() = runTest {
        // given
        syncExchangeRates.sync(Eur)
        byHand(Eur, "GBP" to 0.8, "BGN" to 1.5)

        // when: as Settings does
        amounts.changeBaseCurrency(to = Usd) shouldBe null
        syncExchangeRates.sync(Usd)

        // then: 1 USD = 0.5 EUR = 0.4 GBP = 0.75 BGN
        ratesByHand(Usd) shouldBe mapOf("GBP" to 0.4, "BGN" to 0.75)
        rate(Usd, "EUR") shouldBe 0.5
        rate(Usd, "JPY") shouldBe 80.0
    }

    @Test
    fun `the rate set by hand for the new base currency is turned around`() = runTest {
        // given
        syncExchangeRates.sync(Eur)
        byHand(Eur, "USD" to 1.25, "GBP" to 0.75)

        // when
        amounts.changeBaseCurrency(to = Usd)
        syncExchangeRates.sync(Usd)

        // then
        ratesByHand(Usd) shouldBe mapOf("EUR" to 0.8, "GBP" to 0.6)
    }

    @Test
    fun `a rate changed or removed meanwhile doesn't come back with the currency it was set in`() = runTest {
        // given
        syncExchangeRates.sync(Eur)
        byHand(Eur, "GBP" to 0.8, "BGN" to 1.5, "CHF" to 1.0)
        amounts.changeBaseCurrency(to = Usd)
        syncExchangeRates.sync(Usd)

        // when: in dollars one is changed, one goes back to the market's and one is new
        byHand(Usd, "GBP" to 0.45, "JPY" to 75.0)
        dao.deleteByBaseCurrencyAndCurrency("USD", "CHF")
        amounts.changeBaseCurrency(to = Eur)

        // then
        ratesByHand(Eur) shouldBe mapOf("GBP" to 0.9, "BGN" to 1.5, "JPY" to 150.0)

        // when: all of them removed, in euros
        listOf("GBP", "BGN", "JPY").forEach { dao.deleteByBaseCurrencyAndCurrency("EUR", it) }
        amounts.changeBaseCurrency(to = Usd)

        // then
        ratesByHand(Usd) shouldBe emptyMap()
    }

    @Test
    fun `without a rate between the two currencies the ones set by hand stay where they are`() = runTest {
        // given
        download = "No connection".left()
        byHand(Eur, "GBP" to 0.8)
        byHand(Usd, "GBP" to 0.3)

        // when
        val missingRate = amounts.changeBaseCurrency(to = Usd)

        // then
        missingRate shouldBe MissingRate(from = Eur, to = Usd)
        preferences.baseCurrency() shouldBe "USD"
        ratesByHand(Eur) shouldBe mapOf("GBP" to 0.8)
        ratesByHand(Usd) shouldBe mapOf("GBP" to 0.3)
    }

    @Test
    fun `the ones that stayed where they are, without a rate, are there when that currency is back`() = runTest {
        // given
        download = "No connection".left()
        byHand(Eur, "GBP" to 0.8, "BGN" to 1.5)
        amounts.changeBaseCurrency(to = Usd) shouldBe MissingRate(from = Eur, to = Usd)
        byHand(Usd, "GBP" to 0.3)
        download = ExchangeRatesResponse(mapOf("eur" to 1.0, "usd" to 2.0)).right()

        // when
        amounts.changeBaseCurrency(to = Eur) shouldBe null

        // then: but for the one set again meanwhile
        ratesByHand(Eur) shouldBe mapOf("GBP" to 0.6, "BGN" to 1.5)
        ratesByHand(Usd) shouldBe emptyMap()
    }

    @Test
    fun `a phone with no room for the rate they need keeps its base currency, rather than change it without`() =
        runTest {
            // given
            byHand(Eur, "GBP" to 0.8)
            full = true

            // when
            shouldThrow<SQLiteFullException> { amounts.changeBaseCurrency(to = Usd) }

            // then
            preferences.baseCurrency() shouldBe "EUR"
            ratesByHand(Eur) shouldBe mapOf("GBP" to 0.8)
        }

    @Test
    fun `the rate they carry over at is downloaded when the phone has none`() = runTest {
        // given
        byHand(Eur, "GBP" to 0.8)

        // when
        amounts.changeBaseCurrency(to = Usd) shouldBe null

        // then
        ratesByHand(Usd) shouldBe mapOf("GBP" to 0.4)
    }

    @Test
    fun `the same base currency chosen again leaves the rates set by hand`() = runTest {
        // given
        byHand(Eur, "GBP" to 0.8, "USD" to 1.25)

        // when
        amounts.changeBaseCurrency(to = Eur)

        // then
        ratesByHand(Eur) shouldBe mapOf("GBP" to 0.8, "USD" to 1.25)
    }

    private suspend fun byHand(base: AssetCode, vararg rates: Pair<String, Double>) =
        rates.forEach { (currency, rate) ->
            dao.save(ExchangeRateEntity(base.code, currency, rate, manualOverride = true))
        }

    private suspend fun ratesByHand(base: AssetCode): Map<String, Double> =
        dao.findAllManuallyOverridden().filter { it.baseCurrency == base.code }.associate { it.currency to it.rate }

    private suspend fun rate(base: AssetCode, currency: String): Double? =
        dao.findByBaseCurrencyAndCurrency(base.code, currency)?.rate

    private companion object {
        val Eur = AssetCode.EUR
        val Usd = AssetCode.USD
    }
}
