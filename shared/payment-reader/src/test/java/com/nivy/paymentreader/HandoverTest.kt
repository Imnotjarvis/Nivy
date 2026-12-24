package com.nivy.paymentreader

import android.os.Bundle
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.Instant

class HandoverTest {
    private val time = Instant.parse("2026-12-24T17:41:05.123Z")
    private val money = Reading.Money(
        way = MoneyWay.Spent,
        cents = 5000,
        currency = "$",
        merchant = "AMAZON",
        card = "1501",
        counterpart = Counted(4710, "EUR"),
    )
    private val payment = Handed.Payment("test.bank", time, keyMark = -7, textMark = 65_535, money = money)
    private val notAdded = Handed.NotAdded("test.bank", time, keyMark = 7, why = NotPayment.Declined)

    @Test
    fun `what's handed over reads back as it was`() {
        val leastSaid = payment.copy(
            textMark = 0,
            money = Reading.Money(way = null, cents = 1, currency = "EUR", merchant = null, card = null),
        )
        assertSoftly {
            listOf(payment, leastSaid, notAdded).forEach { handed ->
                written(handed).handed() shouldBe handed
                written(handed).isTest() shouldBe false
                written(handed, test = true).isTest() shouldBe true
            }
        }
    }

    @Test
    fun `the chosen apps and the time a notification was heard read back as they were`() {
        val apps = mapOf("test.bank" to "Bank", "test.wallet" to null)

        bundle().apply { putApps(apps) }.apps() shouldBe apps
        bundle().apply { putTime(time) }.time() shouldBe time
        bundle().time() shouldBe null
    }

    @Test
    fun `a payment with a part that isn't what the reader writes isn't read`() = refused(
        payment,
        "app" to null, "app" to "", "app" to 1L,
        "time" to null, "time" to -1L, "time" to "now",
        "keyMark" to null, "keyMark" to "7", "keyMark" to Long.MIN_VALUE,
        "textMark" to null, "textMark" to -1, "textMark" to 65_536, "textMark" to "7",
        "way" to "Lost", "way" to "", "way" to 1L,
        "cents" to null, "cents" to 0L, "cents" to -5L, "cents" to 100_000_000_001L, "cents" to "5000",
        "currency" to null, "currency" to "", "currency" to "eur", "currency" to "EURO", "currency" to "€",
        "shop" to "", "shop" to "a".repeat(61), "shop" to "BAR\nROMA", "shop" to "BAR\rROMA", "shop" to 1L,
        "card" to "", "card" to "150", "card" to "15011", "card" to "15O1", "card" to 1501L,
        "otherCents" to null, "otherCents" to 0L, "otherCents" to "4710",
        "otherCurrency" to null, "otherCurrency" to "euro", "otherCurrency" to 1L,
    )

    @Test
    fun `why it wasn't added is one of those told, or nothing is read`() {
        val untold = NotPayment.entries.filterNot { it.told }.map { it.name }

        refused(notAdded, *(untold + listOf(null, "Lost", "", 1L)).map { "why" to it }.toTypedArray())
    }

    @Test
    fun `the reader writes only the parts of a payment, never a text`() {
        val values = mutableMapOf<String, Any?>()

        bundle(values).putHanded(payment, test = false)

        values.keys.toList().shouldContainExactly(
            "app", "time", "keyMark", "test", "textMark",
            "cents", "currency", "way", "shop", "card", "otherCents", "otherCurrency",
        )
    }

    // Each change alone, to what was written: another value for a part, or null to take it out.
    private fun refused(handed: Handed, vararg changes: Pair<String, Any?>) = assertSoftly {
        changes.forEach { (key, value) ->
            val values = mutableMapOf<String, Any?>()
            val extras = bundle(values).apply { putHanded(handed, test = false) }
            if (value == null) values.remove(key) else values[key] = value
            withClue("$key: $value") { extras.handed() shouldBe null }
        }
    }

    private fun written(handed: Handed, test: Boolean = false) = bundle().apply { putHanded(handed, test) }

    // Android's own Bundle can't run here. As there, a value of another type reads as its default.
    private fun bundle(values: MutableMap<String, Any?> = mutableMapOf()): Bundle = mockk {
        every { putString(any(), any()) } answers { values[firstArg()] = secondArg<String?>() }
        every { putLong(any(), any()) } answers { values[firstArg()] = secondArg<Long>() }
        every { putInt(any(), any()) } answers { values[firstArg()] = secondArg<Int>() }
        every { putBoolean(any(), any()) } answers { values[firstArg()] = secondArg<Boolean>() }
        every { getString(any()) } answers { values[firstArg()] as? String }
        every { getLong(any()) } answers { values[firstArg()] as? Long ?: 0 }
        every { getLong(any(), any()) } answers { values[firstArg()] as? Long ?: secondArg() }
        every { getInt(any(), any()) } answers { values[firstArg()] as? Int ?: secondArg() }
        every { getBoolean(any()) } answers { values[firstArg()] as? Boolean ?: false }
        every { containsKey(any()) } answers { firstArg() in values }
        every { keySet() } answers { values.keys }
    }
}
