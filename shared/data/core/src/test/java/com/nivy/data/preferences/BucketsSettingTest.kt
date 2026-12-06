package com.nivy.data.preferences

import com.nivy.base.model.Theme
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BucketsSettingTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())

    @Test
    fun `until the buckets are set, there's no salary and nothing set aside as a share`() = runTest {
        preferences.salary() shouldBe 0.0
        preferences.setAsideShare() shouldBe null
        preferences.salaryFromIncome() shouldBe false
    }

    @Test
    fun `the buckets keep whether the salary is each month's income, and the fixed salary for after`() = runTest {
        preferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = true)

        preferences.salaryFromIncome() shouldBe true
        preferences.salary() shouldBe 2_000.0

        preferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = false)

        preferences.salaryFromIncome() shouldBe false
    }

    @Test
    fun `the buckets keep the salary, the share set aside and its amount, the settings' buffer`() = runTest {
        preferences.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0, name = ""))

        preferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2)

        preferences.salary() shouldBe 2_000.0
        preferences.setAsideShare() shouldBe 0.2
        preferences.settings()?.bufferAmount shouldBe 400.0
    }

    @Test
    fun `set aside as an amount, the share set before goes`() = runTest {
        preferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2)

        preferences.setBuckets(salary = 2_000.0, setAside = 350.0, share = null)

        preferences.setAsideShare() shouldBe null
    }

    @Test
    fun `a savings goal set before carries over as what's set aside`() = runTest {
        preferences.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 300.0, name = ""))

        preferences.settings()?.bufferAmount shouldBe 300.0
        preferences.salary() shouldBe 0.0
    }
}
