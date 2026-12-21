package com.nivy.insights.answer

import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

class CalcTest {
    private val figures = mapOf(
        "spending.avg" to Quantity(1_826.78, Amount),
        "income.avg" to Quantity(2_462.5, Amount),
        "split.salary" to Quantity(2_400.0, Amount),
        "spending.2026-11" to Quantity(2_042.66, Amount),
        "spending.2026-10" to Quantity(1_729.56, Amount),
        "c.1.total" to Quantity(4_500.0, Amount),
        "spending.total" to Quantity(9_920.67, Amount),
        "habits.purchases" to Quantity(301.0, Count),
        "split.setAsideShare" to Quantity(0.1, Share),
        "savedShare.avg" to Quantity(0.258, Share),
    )

    // Every plain number as one the person typed, for the arithmetic: FormulaNumbers says which are.
    private fun calc(expression: String): Double? = worked(expression)?.value

    private fun measure(expression: String): Measure? = worked(expression)?.measure

    private fun worked(expression: String, numberOf: (Double) -> Measure? = { Typed }): Quantity? =
        calc(expression, figures::get, numberOf)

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
    fun `a number may have its thousands' commas`() {
        calc("1,000+1") shouldBe 1_001.0
        calc("spending.avg-1,234,567.5") shouldBe (-1_232_740.72 plusOrMinus 1e-6)
        listOf("1,2", "1,20", "1,2000", ",100", "1,,000", "1,000,00").forEach { calc(it).shouldBeNull() }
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

    @Test
    fun `a value keeps what it measures`() {
        measure("-spending.avg") shouldBe Amount
        measure("spending.2026-11-spending.2026-10") shouldBe Amount
        measure("split.salary*split.setAsideShare") shouldBe Amount
        measure("spending.total/habits.purchases") shouldBe Amount
        measure("c.1.total/spending.total") shouldBe Share
        measure("split.setAsideShare*savedShare.avg") shouldBe Share
        measure("habits.purchases/habits.purchases") shouldBe Share
        measure("habits.purchases/4") shouldBe Count
        measure("1+2*3") shouldBe Typed
    }

    @Test
    fun `a typed number adds to a value as one of its kind`() {
        measure("spending.avg+150") shouldBe Amount
        measure("0.4-split.setAsideShare") shouldBe Share
        measure("habits.purchases-1") shouldBe Count
    }

    @Test
    fun `values of different kinds don't add up`() {
        calc("habits.purchases+split.salary").shouldBeNull()
        calc("split.salary-split.setAsideShare").shouldBeNull()
        calc("savedShare.avg+habits.purchases").shouldBeNull()
    }

    @Test
    fun `a product scales a value by a number, or an amount by a share`() {
        calc("split.salary*spending.avg").shouldBeNull()
        calc("split.salary*habits.purchases").shouldBeNull()
        calc("habits.purchases*split.setAsideShare").shouldBeNull()
        calc("habits.purchases*habits.purchases").shouldBeNull()
    }

    @Test
    fun `a division compares two of a kind, or shares an amount out over a count`() {
        calc("split.salary/split.setAsideShare").shouldBeNull()
        calc("habits.purchases/split.salary").shouldBeNull()
        calc("2/split.salary").shouldBeNull()
        calc("2/habits.purchases").shouldBeNull()
    }

    @Test
    fun `a factor scales an amount or a count, and adds to nothing`() {
        val twelve: (Double) -> Measure? = { if (it == 12.0) Factor else null }
        worked("spending.avg*12", twelve)?.measure shouldBe Amount
        worked("spending.total/12", twelve)?.measure shouldBe Amount
        worked("habits.purchases*12", twelve)?.measure shouldBe Count
        worked("12", twelve)?.measure shouldBe Factor
        worked("split.setAsideShare*12", twelve).shouldBeNull()
        worked("spending.avg+12", twelve).shouldBeNull()
    }

    @Test
    fun `a number numberOf doesn't allow can't be worked out`() {
        worked("spending.avg*12") { null }.shouldBeNull()
        worked("9999") { null }.shouldBeNull()
    }
}
