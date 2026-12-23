package com.nivy.insights.answer

import com.nivy.insights.answer.Measure.Amount
import com.nivy.insights.answer.Measure.Count
import com.nivy.insights.answer.Measure.Factor
import com.nivy.insights.answer.Measure.Share
import com.nivy.insights.answer.Measure.Typed
import com.nivy.insights.answer.Measure.Whole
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

    // Every plain number as one that scales, for the arithmetic: TypedNumbers says what each may be.
    private fun calc(expression: String): Double? = worked(expression)?.value

    private fun measure(expression: String): Measure? = worked(expression)?.measures?.single()

    private fun worked(expression: String, measuresOf: (Double) -> Set<Measure> = { setOf(Typed) }): Quantity? =
        calc(expression, figures::get, measuresOf)

    // Every plain number as one the model came up with.
    private val modelsOwn: (Double) -> Set<Measure> = { emptySet() }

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
        measure("split.setAsideShare*savedShare.avg") shouldBe Share
        measure("habits.purchases/4") shouldBe Count
        measure("1+2*3") shouldBe Typed
    }

    @Test
    fun `two of a kind divide into a share, or how many times one goes in the other`() {
        worked("c.1.total/spending.total")?.measures shouldBe setOf(Share, Count)
        worked("habits.purchases/habits.purchases")?.measures shouldBe setOf(Share, Count)
        measure("split.salary*(c.1.total/spending.total)") shouldBe Amount
        measure("spending.total/spending.avg/4+habits.purchases") shouldBe Count
    }

    @Test
    fun `a number that may be one of several things is any of them that goes`() {
        // given: numbers that scale, or are amounts themselves
        val either: (Double) -> Set<Measure> = { setOf(Typed, Amount) }

        // then
        worked("200/spending.avg", either)?.measures shouldBe setOf(Share, Count)
        worked("split.salary+300*2*4", either)?.measures shouldBe setOf(Amount)
        worked("200/habits.purchases", either)?.measures shouldBe setOf(Amount)
        worked("200+habits.purchases", either)?.measures shouldBe setOf(Count)
        worked("split.setAsideShare/200*split.setAsideShare", either)?.measures shouldBe setOf(Share)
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
        val twelve: (Double) -> Set<Measure> = { if (it == 12.0) setOf(Factor) else emptySet() }
        worked("spending.avg*12", twelve)?.measures shouldBe setOf(Amount)
        worked("spending.total/12", twelve)?.measures shouldBe setOf(Amount)
        worked("habits.purchases*12", twelve)?.measures shouldBe setOf(Count)
        worked("12", twelve)?.measures shouldBe setOf(Factor)
        worked("split.setAsideShare*12", twelve).shouldBeNull()
        worked("spending.avg+12", twelve).shouldBeNull()
    }

    @Test
    fun `a whole goes with a share, added or taken away, and with nothing else`() {
        val one: (Double) -> Set<Measure> = { if (it == 1.0) setOf(Whole) else emptySet() }
        worked("1-savedShare.avg", one) shouldBe Quantity(0.742, Share)
        worked("split.salary*(1+split.setAsideShare)", one)?.run {
            value shouldBe (2_640.0 plusOrMinus 1e-9)
            measures shouldBe setOf(Amount)
        }
        // By hand: 313.10 more than 1,729.56 is 18.1% more.
        worked("spending.2026-11/spending.2026-10-1", one)?.run {
            value shouldBe (0.18103 plusOrMinus 1e-5)
            measures shouldBe setOf(Share)
        }
        // and never a way to another number
        listOf("1+1", "spending.avg*(1+1+1)", "spending.avg/1", "spending.avg+1", "habits.purchases-1").forEach {
            worked(it, one).shouldBeNull()
        }
    }

    @Test
    fun `a number the model came up with goes with nothing`() {
        listOf("spending.avg*9", "spending.avg+9", "9", "9*2").forEach { worked(it, modelsOwn).shouldBeNull() }
    }

    @Test
    fun `but a sum may be divided by how many values it adds up, for their average`() {
        // By hand: 2,042.66 and 1,729.56 are 1,886.11 on average.
        val sum = "spending.2026-11+spending.2026-10"
        worked("($sum)/2", modelsOwn)?.run {
            value shouldBe (1_886.11 plusOrMinus 1e-9)
            measures shouldBe setOf(Amount)
        }
        listOf("($sum+income.avg)/3-($sum)/2", "(($sum)+(income.avg-spending.avg))/3", "($sum-spending.avg)/2")
            .forEach { worked(it, modelsOwn)?.measures shouldBe setOf(Amount) }
        // and by no other number, nor a difference
        listOf("($sum)/3", "$sum/2", "(spending.2026-11-spending.2026-10)/2", "($sum)*2/2", "($sum)/2/2")
            .forEach { worked(it, modelsOwn).shouldBeNull() }
    }
}
