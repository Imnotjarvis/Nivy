package com.nivy.design.system.colors

import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test

class IncomeExpenseColorsTest {
    @Test
    fun `on light backgrounds income and expenses read at 4,5 to 1`() {
        for (background in listOf(White, MediumWhite, BackgroundLight)) {
            contrast(incomeGreen(background), background) shouldBeGreaterThanOrEqual TextContrast
            contrast(expenseRed(background), background) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `on dark backgrounds they read at 4,5 to 1 too`() {
        for (background in listOf(Black, MediumBlack, TrueBlack, CardDark, BackgroundDark)) {
            contrast(incomeGreen(background), background) shouldBeGreaterThanOrEqual TextContrast
            contrast(expenseRed(background), background) shouldBeGreaterThanOrEqual TextContrast
        }
    }

    @Test
    fun `they keep their color in minimal colors`() {
        val green = incomeGreen(Black)
        ColorMode.minimal = true
        try {
            incomeGreen(Black) shouldBe green
            expenseRed(White) shouldBe expenseRed(MediumWhite)
            (incomeGreen(White).red == incomeGreen(White).green) shouldBe false
        } finally {
            ColorMode.minimal = false
        }
    }
}
