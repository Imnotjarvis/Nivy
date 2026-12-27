package com.nivy.exchangerates

import android.database.sqlite.SQLiteFullException
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.write.WriteExchangeRatesDao
import com.nivy.data.db.entity.ExchangeRateEntity
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.remote.RemoteExchangeRatesDataSource
import com.nivy.data.remote.responses.ExchangeRatesResponse
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.mapper.ExchangeRateMapper
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.exchangerates.data.RateUi
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Instant

/** "Back to the market rate" over the real use case and an in-memory DAO: 1 EUR = 0.86 GBP on the market. */
class BackToMarketRateTest {
    private val dao = FakeExchangeRatesDao()

    // Whether the phone has no room for the rates of a download.
    private var full = false
    private val writeDao = object : WriteExchangeRatesDao by dao {
        override suspend fun saveMany(value: List<ExchangeRateEntity>) {
            if (full) throw SQLiteFullException("database or disk is full")
            dao.saveMany(value)
        }
    }
    private var downloading = CompletableDeferred(Unit)
    private var download: Either<String, ExchangeRatesResponse> =
        ExchangeRatesResponse(mapOf("eur" to 1.0, "gbp" to 0.86)).right()
    private val preferences = AppPreferences(InMemoryPreferencesDataStore()).also {
        runBlocking { it.setBaseCurrency("EUR") }
    }
    private val repository = ExchangeRatesRepository(
        mapper = ExchangeRateMapper(),
        exchangeRatesDao = dao,
        writeExchangeRatesDao = writeDao,
        remoteExchangeRatesDataSource = mockk<RemoteExchangeRatesDataSource> {
            coEvery { fetchEurExchangeRates() } coAnswers {
                downloading.await()
                download
            }
        },
        dispatchers = TestDispatchersProvider,
    )
    private val toaster = mockk<Toaster>(relaxed = true)
    private val viewModel = ExchangeRatesViewModel(
        syncExchangeRatesUseCase = SyncExchangeRatesUseCase(
            repository = repository,
            appPreferences = preferences,
            timeProvider = mockk<TimeProvider> { every { utcNow() } returns Instant.parse("2026-11-15T12:00:00Z") },
            dataObserver = DataObserver(),
        ),
        currencyRepo = CurrencyRepository(preferences, TestDispatchersProvider),
        exchangeRatesRepo = repository,
        dispatchers = TestDispatchersProvider,
        toaster = toaster,
        userWrites = UserWrites(toaster, mockk(relaxed = true)),
    )

    @Test
    fun `the market's rate takes the place of the one set by hand, and of no other`() {
        // given
        byHand("GBP", 0.5)
        byHand("USD", 1.25)

        // when
        onThePage { backToMarket("GBP") }

        // then
        rates() shouldBe mapOf("EUR" to (1.0 to false), "GBP" to (0.86 to false), "USD" to (1.25 to true))
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
    }

    @Test
    fun `when the market's rate can't be downloaded the one set by hand is there still, and it's told`() {
        // given
        byHand("GBP", 0.5)

        // when
        onThePage {
            download = "No connection".left()
            backToMarket("GBP")
        }

        // then
        rates()["GBP"] shouldBe (0.5 to true)
        coVerify(exactly = 1) { toaster.show(R.string.msg_exchange_rates_not_downloaded) }
    }

    @Test
    fun `on a phone with no room for the market's rate the one set by hand is there still, and it's told`() {
        // given
        byHand("GBP", 0.5)

        // when
        onThePage {
            full = true
            backToMarket("GBP")
        }

        // then
        rates()["GBP"] shouldBe (0.5 to true)
        coVerify(exactly = 1) { toaster.show(R.string.msg_rate_not_removed) }
        coVerify(exactly = 0) { toaster.show(R.string.msg_exchange_rates_not_downloaded) }
    }

    @Test
    fun `while the market's rate downloads the one set by hand is there, should the app end`() {
        // given
        byHand("GBP", 0.5)

        onThePage {
            // when
            downloading = CompletableDeferred()
            backToMarket("GBP")

            // then
            rates()["GBP"] shouldBe (0.5 to true)

            // when
            downloading.complete(Unit)

            // then
            rates()["GBP"] shouldBe (0.86 to false)
        }
    }

    @Test
    fun `a rate set by hand while the market's downloads is the one that stays`() {
        // given
        byHand("GBP", 0.5)

        // when
        onThePage {
            downloading = CompletableDeferred()
            backToMarket("GBP")
            byHand("GBP", 0.75)
            downloading.complete(Unit)
        }

        // then
        rates()["GBP"] shouldBe (0.75 to true)
    }

    @Test
    fun `a rate of a currency the market doesn't have goes`() {
        // given
        byHand("BGN", 2.0)

        // when
        onThePage { backToMarket("BGN") }

        // then
        rates() shouldBe mapOf("EUR" to (1.0 to false), "GBP" to (0.86 to false))
    }

    // Its own download, as it opens, comes first.
    private fun onThePage(actions: () -> Unit) =
        runComposeTest(present = { viewModel.uiState() }, actions = actions) {}

    private fun byHand(currency: String, rate: Double) =
        runBlocking { dao.save(ExchangeRateEntity("EUR", currency, rate, manualOverride = true)) }

    private fun backToMarket(currency: String) =
        viewModel.onEvent(RatesEvent.RemoveOverride(RateUi("EUR", currency, rates().getValue(currency).first)))

    // Each currency's rate, and whether it's set by hand.
    private fun rates(): Map<String, Pair<Double, Boolean>> =
        runBlocking { dao.findAll().first() }.associate { it.currency to (it.rate to it.manualOverride) }
}
