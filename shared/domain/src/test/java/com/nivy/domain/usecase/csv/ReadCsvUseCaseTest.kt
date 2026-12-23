package com.nivy.domain.usecase.csv

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.io.IOException

class ReadCsvUseCaseTest {

    private val readCsv = ReadCsvUseCase()

    @Test
    fun `commas separate values, and quotes keep a comma inside one`() {
        // when
        val rows = readCsv.readCsv("Amount,Title\n12.50,\"Coffee, croissant\"\n")

        // then
        rows shouldBe listOf(listOf("Amount", "Title"), listOf("12.50", "Coffee, croissant"))
    }

    @Test
    fun `with semicolons, a decimal comma stays in its value`() {
        // when
        val rows = readCsv.readCsv("Amount;Title\n12,50;\"Coffee; croissant\"\n", separator = ';')

        // then
        rows shouldBe listOf(listOf("Amount", "Title"), listOf("12,50", "Coffee; croissant"))
    }

    @Test
    fun `a line break or a quote inside quotes is part of its value`() {
        // when
        val rows = readCsv.readCsv("Lunch,\"Pasta\nand \"\"vino\"\"\",20\nBus,\"\",2")

        // then
        rows shouldBe listOf(listOf("Lunch", "Pasta\nand \"vino\"", "20"), listOf("Bus", "", "2"))
    }

    @Test
    fun `lines end as any system ends them`() {
        listOf("\n", "\r\n", "\r").forEach { end ->
            // when
            val rows = readCsv.readCsv("Amount,Title${end}2,\"Bus${end}ticket\"$end")

            // then
            rows shouldBe listOf(listOf("Amount", "Title"), listOf("2", "Bus\nticket"))
        }
    }

    @Test
    fun `empty values and empty lines stay`() {
        // when
        val rows = readCsv.readCsv(",Title,\n\n2,,\n")

        // then
        rows shouldBe listOf(listOf("", "Title", ""), listOf(""), listOf("2", "", ""))
    }

    @Test
    fun `a quote after a value's start is part of it, and doesn't reach into the next line`() {
        // when
        val rows = readCsv.readCsv("300,Screen 27\"\n12,The \"Blue\" bar\n2,Bus\n")

        // then
        rows shouldBe listOf(
            listOf("300", "Screen 27\""),
            listOf("12", "The \"Blue\" bar"),
            listOf("2", "Bus"),
        )
    }

    @Test
    fun `two quotes are one of the text, also where the quotes around the value are missing`() {
        // when
        val rows = readCsv.readCsv("12,The \"\"Blue\"\" bar\n300,\"Screen, 27\"\"\"\n")

        // then
        rows shouldBe listOf(listOf("12", "The \"Blue\" bar"), listOf("300", "Screen, 27\""))
    }

    @Test
    fun `a quote that never closes fails, as the rest of the file would be one value`() {
        shouldThrow<IOException> {
            readCsv.readCsv("Title,Amount\n\"Coffee,2\nBus,3\n")
        }
    }

    @Test
    fun `skipped lines are left out`() {
        // when
        val rows = readCsv.readCsv("My bank\nTitle,Amount\nBus,2\n", skipLines = 1)

        // then
        rows shouldBe listOf(listOf("Title", "Amount"), listOf("Bus", "2"))
    }

    @Test
    fun `a file without text has no rows`() {
        readCsv.readCsv("") shouldBe emptyList()
    }
}
