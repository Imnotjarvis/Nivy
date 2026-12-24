package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** A plan always has its next payment planned, however many years away. */
class LongIntervalPlanTest : PlanTest() {
    @Test
    fun `a plan every five years goes on to its end, and only then goes`() = runTest {
        // given
        val passport = plan(from = "2026-11-20", to = "2037-01-15", every = IntervalType.YEAR, n = 5)
        passport.unpaid() shouldBe listOf(at("2026-11-20"))

        // when
        passport.pay("2026-11-20")

        // then
        passport.unpaid() shouldBe listOf(at("2031-11-20"))
        passport.dates() shouldBe PlanDates(next = at("2031-11-20"))

        // when
        passport.skip("2031-11-20")

        // then
        passport.unpaid() shouldBe listOf(at("2036-11-20"))

        // when: 2041 is past its end
        passport.pay("2036-11-20")

        // then
        passport.unpaid() shouldBe emptyList()
        passport.kept() shouldBe null
    }

    @Test
    fun `a plan every three years paid on its day has its next one, a leap year on`() = runTest {
        // given: due today, November 15
        val inspection = plan(from = "2026-11-15", to = "2033-01-15", every = IntervalType.YEAR, n = 3)

        // when
        inspection.pay("2026-11-15")

        // then
        inspection.unpaid() shouldBe listOf(at("2029-11-15"))
    }

    @Test
    fun `a monthly plan paid three years ahead goes on to its end`() = runTest {
        // given
        val rent = plan(from = "2026-11-20", to = "2030-12-31")

        // when: 36 are planned, up to three years from now
        val planned = rent.unpaid()
        planned.last() shouldBe at("2029-10-20")
        planned.forEach { pay(rent.payment(it)) }

        // then
        rent.unpaid() shouldBe listOf(at("2029-11-20"))
    }

    @Test
    fun `without an end, the next payment comes once after an Undo too`() = runTest {
        // given
        val passport = plan(from = "2026-11-20", to = null, every = IntervalType.YEAR, n = 5)

        // when
        passport.pay("2026-11-20")
        undo()

        // then
        passport.unpaid() shouldBe listOf(at("2026-11-20"))

        // when
        passport.pay("2026-11-20")

        // then
        passport.unpaid() shouldBe listOf(at("2031-11-20"))
    }

    @Test
    fun `changed with an earlier one to pay again, a plan keeps its next payment`() = runTest {
        // given: its next one was planned, and then the one before is back, as from a backup
        val passport = plan(from = "2026-11-20", to = null, every = IntervalType.YEAR, n = 5)
        val first = passport.payment("2026-11-20")
        passport.pay("2026-11-20")
        save(first)

        // when
        passport.edited()

        // then
        passport.unpaid() shouldBe listOf(at("2026-11-20"), at("2031-11-20"))
    }

    @Test
    fun `a plan left without its next payment has it once it's changed`() = runTest {
        // given: paid in a version that planned none this far away
        val passport = plan(from = "2026-11-20", to = null, every = IntervalType.YEAR, n = 5)
        passport.pay("2026-11-20")
        passport.loses("2031-11-20")
        passport.forgetsItsLastDate()

        // when
        passport.edited()

        // then
        passport.unpaid() shouldBe listOf(at("2031-11-20"))
    }

    @Test
    fun `its payment deleted from its page, a plan every five years has the next one, and Undo brings it back`() =
        runTest {
            // given
            val passport = plan(from = "2026-11-20", to = null, every = IntervalType.YEAR, n = 5)
            val payment = passport.payment("2026-11-20")

            // when
            passport.delete("2026-11-20")

            // then
            passport.unpaid() shouldBe listOf(at("2031-11-20"))
            passport.dates() shouldBe PlanDates(next = at("2031-11-20"))

            // when
            undo()

            // then
            passport.unpaid() shouldBe listOf(at("2026-11-20"))
            passport.payment("2026-11-20") shouldBe payment
        }
}
