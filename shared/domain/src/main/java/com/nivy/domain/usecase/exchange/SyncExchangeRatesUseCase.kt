package com.nivy.domain.usecase.exchange

import android.database.sqlite.SQLiteException
import arrow.core.Either
import arrow.core.left
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.right
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.ExchangeRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.ExchangeRatesRepository
import timber.log.Timber
import java.io.IOException
import java.time.Duration
import javax.inject.Inject

class SyncExchangeRatesUseCase @Inject constructor(
    private val repository: ExchangeRatesRepository,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val dataObserver: DataObserver,
) {
    /**
     * Downloads the rates unless they were downloaded for [baseCurrency] less than a day ago: they
     * change once a day, and the app used to download them on every launch.
     */
    suspend fun syncIfDue(baseCurrency: AssetCode): Either<String, Unit> {
        val syncedAt = appPreferences.exchangeRatesSyncedAt(baseCurrency.code)
        val now = timeProvider.utcNow()
        // A time ahead of now means the clock was set back since: the day can't be counted from it.
        val due = syncedAt == null || syncedAt.isAfter(now) || Duration.between(syncedAt, now) >= SyncInterval
        return if (due) sync(baseCurrency) else Unit.right()
    }

    /**
     * Downloads the rates for [baseCurrency], and tells the page on screen once they're saved. Rates the
     * phone has no room for end as a failed download does.
     */
    suspend fun sync(baseCurrency: AssetCode): Either<String, Unit> = try {
        syncOrThrow(baseCurrency)
    } catch (e: SQLiteException) {
        notSaved(e)
    } catch (e: IOException) {
        notSaved(e)
    }

    /**
     * [sync] for a change that converts amounts at the rates.
     * @throws SQLiteException or IOException when the phone has no room for them: the change isn't to be made
     * without, as it is offline.
     */
    suspend fun syncOrThrow(baseCurrency: AssetCode): Either<String, Unit> = download(baseCurrency, leaving = null)

    /**
     * Downloads the rates, and puts the market's for [currency] in the place of the one set by hand: that one
     * is there until then, and goes too when the market has none. One set meanwhile stays.
     * @throws SQLiteException or IOException when the phone has no room for them.
     */
    suspend fun backToMarket(baseCurrency: AssetCode, currency: AssetCode): Either<String, Unit> =
        download(baseCurrency, leaving = repository.findRate(baseCurrency, currency))

    // The rates set by hand stay as they are, but for the one [leaving].
    private suspend fun download(baseCurrency: AssetCode, leaving: ExchangeRate?): Either<String, Unit> = either {
        val eurRates = repository.fetchEurExchangeRates().bind()
            .associateBy(ExchangeRate::currency)
            .mapValues { it.value.rate }

        /* At this point we must have non-empty EUR rates
           Now we must convert them to base currency

        "eur": {
            "bgn": 1.955902,
            "usd": 1.062366,
        }
         */
        val eurToBaseRate = eurRates[baseCurrency]
        ensure(eurToBaseRate != null) { "EUR to ${baseCurrency.code} rate not found." }

        val baseCurrencyRates = eurRates.mapNotNull { (target, rate) ->
            either {
                val baseTargetRate = rate.value / eurToBaseRate.value
                ExchangeRate(
                    baseCurrency = baseCurrency,
                    currency = target,
                    rate = PositiveDouble.from(baseTargetRate).bind(),
                    manualOverride = false
                )
            }.getOrNull()
        }.toList()
        Timber.d("Updating %d exchange rates", baseCurrencyRates.size)
        val setByHand = repository.findAllManuallyOverridden()
        val manuallyOverridden = setByHand
            .filter { it != leaving }
            .map { it.identifier() }
            .toSet()
        val newRatesToSave = baseCurrencyRates.mapNotNull { newRate ->
            val hasManualOverride = newRate.identifier() in manuallyOverridden
            // Only save exchange rates that are not overridden
            newRate.takeIf { !hasManualOverride }
        }
        val gone = leaving?.takeIf { it in setByHand && newRatesToSave.none { new -> new.currency == it.currency } }
        repository.saveManyRates(newRatesToSave)
        gone?.let { repository.deleteByBaseCurrencyAndCurrency(it.baseCurrency, it.currency) }
        appPreferences.setExchangeRatesSynced(baseCurrency.code, timeProvider.utcNow())
        // Last: Home loads again on it, and then syncs what's due, which this no longer is.
        if (newRatesToSave.isNotEmpty()) dataObserver.post(DataWriteEvent.ExchangeRatesChanged)
    }

    private fun notSaved(e: Exception): Either<String, Unit> {
        Timber.e(e)
        return "The rates couldn't be saved.".left()
    }

    private fun ExchangeRate.identifier(): AssetCodeId = AssetCodeId(
        baseCurrency = baseCurrency,
        currency = currency
    )

    data class AssetCodeId(
        val baseCurrency: AssetCode,
        val currency: AssetCode,
    )

    private companion object {
        val SyncInterval: Duration = Duration.ofDays(1)
    }
}
