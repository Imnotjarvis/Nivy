package com.nivy.insights.answer

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

class CalcTest {
    private val figures = mapOf(
        "spending.avg" to 1_826.78,
        "income.avg" to 2_462.5,
        "split.salary" to 2_400.0,
        "spending.2026-11" to 2_042.66,
        "spending.2026-10" to 1_729.56,
        "c.1.total" to 4_500.0,
        "spending.total" to 9_920.67,
        "habits.purchases" to 301.0,
    )

    private fun calc(expression: String): Double? = calc(expression, figures::get)

    @Test
    fun `numbers add, take away, multiply and divide, products first`() {
        calc("1+2*3") shouldBe 7.0
        calc("(1+2)*3") shouldBe 9.0
        calc("10/4") shouldBe 2.5
        calc("2*3-4/2") shouldBe 4.0
        calc(" 7 - 2 - 1 ") shouldBe 4.0
        calc(".5*4") shouldBe 2.0
    }

    @Test
    fun `a sign goes before a number, an id or brackets`() {
        calc("-2*3") shouldBe -6.0
        calc("-(1+2)") shouldBe -3.0
        calc("+2--3") shouldBe 5.0
        calc("-spending.avg") shouldBe -1_826.78
    }

    @Test
    fun `an id stands for its figure's value`() {
        calc("spending.avg*12") shouldBe (21_921.36 plusOrMinus 1e-9)
        calc("split.salary*0.4") shouldBe (960.0 plusOrMinus 1e-9)
        calc("c.1.total/spending.total") shouldBe (4_500.0 / 9_920.67 plusOrMinus 1e-12)
        calc("habits.purchases/4") shouldBe 75.25
    }

    @Test
    fun `a dash after an id is a minus, unless the id goes on with it`() {
        calc("income.avg-spending.avg") shouldBe (635.72 plusOrMinus 1e-9)
        calc("spending.2026-11-spending.2026-10") shouldBe (313.1 plusOrMinus 1e-9)
        calc("spending.2026-11 - spending.2026-10") shouldBe (313.1 plusOrMinus 1e-9)
        calc("spending.2026-11-(spending.2026-10)") shouldBe (313.1 plusOrMinus 1e-9)
    }

    @Test
    fun `an id it doesn't know can't be worked out`() {
        calc("spending.max*2").shouldBeNull()
        calc("spending.2026-12").shouldBeNull()
        calc("Spending.avg").shouldBeNull()
        calc("spending").shouldBeNull()
    }

    @Test
    fun `nor can a division by zero`() {
        calc("spending.avg/0").shouldBeNull()
        calc("1/(2-2)").shouldBeNull()
    }

    @Test
    fun `nor anything that isn't arithmetic`() {
        listOf("", " ", "1+", "*3", "(1+2", "1+2)", "1 2", "2(3)", "1e3", "2^3", "1..5", "spending.avg;", "max(1,2)")
            .forEach { calc(it).shouldBeNull() }
    }

    @Test
    fun `brackets nest`() {
        calc("((1+2)*(3+4))/7") shouldBe 3.0
    }
}
