package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.ZoneId

/** What a plan with an end date planned once doesn't come back, unless Undo brings it back. */
class EndingPlanTest : PlanTest() {
    @Test
    fun `the last payment skipped while an earlier one is unpaid stays gone, and the plan ends without it`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")

        // when
        course.skip("2026-12-01")
        course.pay("2026-10-01")

        // then: it isn't the next one either
        course.unpaid() shouldBe listOf(at("2026-11-01"))
        course.dates() shouldBe PlanDates(overdueSince = at("2026-11-01"))

        // when
        course.pay("2026-11-01")

        // then
        course.unpaid() shouldBe emptyList()
        course.kept() shouldBe null
    }

    @Test
    fun `the last payment moved earlier doesn't come back on the day it was planned for`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.move("2026-12-01", to = "2026-11-20")

        // when
        course.pay("2026-10-01")
        course.pay("2026-11-20")

        // then
        course.unpaid() shouldBe listOf(at("2026-11-01"))
    }

    @Test
    fun `the last payment deleted from its page doesn't come back`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.delete("2026-12-01")

        // when
        course.pay("2026-10-01")

        // then
        course.unpaid() shouldBe listOf(at("2026-11-01"))
    }

    @Test
    fun `the only payment left deleted from its page ends the plan, and Undo brings both back`() = runTest {
        // given: a payment made once, and a course down to its last one
        val dentist = plan(from = "2026-11-20", to = null, every = null)
        val course = plan(from = "2026-11-01", to = "2026-12-15")
        course.pay("2026-11-01")

        listOf(dentist to "2026-11-20", course to "2026-12-01").forEach { (plan, last) ->
            val kept = plan.kept()

            // when
            plan.delete(last)

            // then
            plan.unpaid() shouldBe emptyList()
            plan.kept() shouldBe null

            // when
            undo()

            // then
            plan.unpaid() shouldBe listOf(at(last))
            plan.kept() shouldBe kept
        }
    }

    @Test
    fun `paid in a time zone that keeps its clocks as they are, the last one skipped stays gone`() = runTest {
        // given: July 1, planned in Madrid for noon, is an hour later on that day by Dubai's count
        zone = ZoneId.of("Europe/Madrid")
        val course = plan(from = "2026-11-01", to = "2027-07-15")
        course.skip("2027-07-01")
        val first = course.payment("2026-11-01")
        val rest = course.unpaid().drop(1)
        zone = ZoneId.of("Asia/Dubai")

        // when
        pay(first)

        // then
        course.unpaid() shouldBe rest

        // when
        course.edited()

        // then
        course.unpaid() shouldBe rest
    }

    @Test
    fun `the payment planned after one taken back is planned again once it's paid`() = runTest {
        // given: 92 days, the first 72 planned
        val parking = plan(from = "2026-11-01", to = "2027-01-31", every = IntervalType.DAY)
        parking.unpaid().last() shouldBe at("2027-01-11")
        parking.pay("2026-11-01")
        parking.unpaid().last() shouldBe at("2027-01-12")

        // when
        undo()

        // then
        parking.unpaid().size shouldBe 72
        parking.unpaid().last() shouldBe at("2027-01-11")

        // when
        parking.pay("2026-11-01")

        // then
        parking.unpaid().size shouldBe 72
        parking.unpaid().last() shouldBe at("2027-01-12")
    }

    @Test
    fun `a plan changed before a payment is taken back keeps what it planned since, each once`() = runTest {
        // given
        val parking = plan(from = "2026-11-01", to = "2027-01-31", every = IntervalType.DAY)
        parking.pay("2026-11-01")
        parking.edited { copy(startDate = at("2026-12-01")) }

        // when
        undo()
        parking.pay("2026-11-01")

        // then: December and January
        parking.unpaid().size shouldBe 62
        parking.unpaid().toSet().size shouldBe 62
    }

    @Test
    fun `a plan from before it remembered its last date plans on after the latest of its payments`() = runTest {
        // given
        val parking = plan(from = "2026-11-01", to = "2027-01-31", every = IntervalType.DAY)
        parking.forgetsItsLastDate()

        // when
        parking.pay("2026-11-01")

        // then
        parking.unpaid().last() shouldBe at("2027-01-12")
        parking.kept()?.plannedUntil shouldBe at("2027-01-12")
    }
}
