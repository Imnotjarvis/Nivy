package com.nivy.base.kotlinxserilzation

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class KSerializerDatesTest {
    @Test
    fun `a day is kept as its ISO text and read back`() {
        val day = LocalDate.of(2026, 11, 28)

        val text = Json.encodeToString(KSerializerLocalDate, day)

        text shouldBe "\"2026-11-28\""
        Json.decodeFromString(KSerializerLocalDate, text) shouldBe day
    }

    @Test
    fun `a month is kept as its ISO text and read back`() {
        val month = YearMonth.of(2026, 11)

        val text = Json.encodeToString(KSerializerYearMonth, month)

        text shouldBe "\"2026-11\""
        Json.decodeFromString(KSerializerYearMonth, text) shouldBe month
    }

    @Test
    fun `text that's no day or no month doesn't read, as any text of the wrong type doesn't`() {
        listOf("\"2026-02-30\"", "\"2026-11\"", "\"\"").forEach { text ->
            shouldThrow<SerializationException> { Json.decodeFromString(KSerializerLocalDate, text) }
        }
        listOf("\"2026-13\"", "\"2026-11-28\"", "\"\"").forEach { text ->
            shouldThrow<SerializationException> { Json.decodeFromString(KSerializerYearMonth, text) }
        }
    }
}
