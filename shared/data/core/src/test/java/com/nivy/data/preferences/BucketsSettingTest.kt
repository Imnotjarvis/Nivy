package com.nivy.data.preferences

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.YearMonth

class BucketsSettingTest {
    private val store = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(store)

    @Test
    fun `until the buckets are set, there's no salary and nothing set aside as a share`() = runTest {
        preferences.buckets() shouldBe
            BucketsSettings(salary = 0.0, setAside = 0.0, share = null, fromIncome = false, carrySince = null)
    }

    @Test
    fun `the buckets keep whether the salary is each month's income, and the fixed salary for after`() = runTest {
        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = true))

        preferences.buckets().fromIncome shouldBe true
        preferences.buckets().salary shouldBe 2_000.0

        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = false))

        preferences.buckets().fromIncome shouldBe false
    }

    @Test
    fun `the buckets keep the salary, the share set aside and its amount, the settings' buffer`() = runTest {
        preferences.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0))

        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2))

        preferences.buckets().salary shouldBe 2_000.0
        preferences.buckets().share shouldBe 0.2
        preferences.settings()?.bufferAmount shouldBe 400.0
    }

    @Test
    fun `the salary and what's set aside follow the base currency at its rate, and the share stays`() = runTest {
        // given
        preferences.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0))
        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2))

        // when
        preferences.setBaseCurrency("USD", rate = 1.5)

        // then
        preferences.baseCurrency() shouldBe "USD"
        preferences.buckets().salary shouldBe 3_000.0
        preferences.settings()?.bufferAmount shouldBe 600.0
        preferences.buckets().share shouldBe 0.2
    }

    @Test
    fun `set aside as an amount, the share set before goes`() = runTest {
        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2))

        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 350.0, share = null))

        preferences.buckets().share shouldBe null
    }

    @Test
    fun `the buckets keep the month the spending money carries over from, as its year and month`() = runTest {
        preferences.setBuckets(
            BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2, carrySince = YearMonth.of(2026, 6))
        )

        preferences.buckets().carrySince shouldBe YearMonth.of(2026, 6)
        store.data.first()[stringPreferencesKey("buckets_carry_since")] shouldBe "2026-06"
    }

    @Test
    fun `with the carry-over off, the month kept before goes`() = runTest {
        // given June kept before
        store.edit { it[stringPreferencesKey("buckets_carry_since")] = "2026-06" }

        // when
        preferences.setBuckets(BucketsSettings(salary = 2_000.0, setAside = 400.0, share = 0.2, carrySince = null))

        // then
        store.data.first()[stringPreferencesKey("buckets_carry_since")] shouldBe null
    }

    @Test
    fun `a month to carry over from that can't be read is off`() = runTest {
        store.edit { it[stringPreferencesKey("buckets_carry_since")] = "June" }

        preferences.buckets().carrySince shouldBe null
    }

    @Test
    fun `a savings goal set before carries over as what's set aside`() = runTest {
        preferences.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 300.0))

        preferences.settings()?.bufferAmount shouldBe 300.0
        preferences.buckets().salary shouldBe 0.0
    }
}
