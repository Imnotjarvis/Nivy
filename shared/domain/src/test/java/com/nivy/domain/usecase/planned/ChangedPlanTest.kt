package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import com.nivy.data.model.primitive.NotBlankTrimmedString
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.ZoneId

/** A plan changed in its editor keeps its payments moved to another day, and brings back none that's gone. */
class ChangedPlanTest : PlanTest() {
    @Test
    fun `a payment moved to another day stays there, and the last one skipped stays gone`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.move("2026-11-01", to = "2026-11-10")
        course.skip("2026-12-01")

        // when: saved at each change
        course.edited { copy(title = NotBlankTrimmedString.unsafe("Dance")) }
        course.edited { copy(title = NotBlankTrimmedString.unsafe("Dance course")) }
        course.pay("2026-10-01")

        // then
        course.unpaid() shouldBe listOf(at("2026-11-10"))
    }

    @Test
    fun `a payment moved onto another one's day stays beside it`() = runTest {
        // given
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.move("2026-11-01", to = "2026-12-01")

        // when
        course.edited()

        // then
        course.unpaid() shouldBe listOf(at("2026-10-01"), at("2026-12-01"), at("2026-12-01"))
    }

    @Test
    fun `a payment moved past the end stays, on a day of the plan's or not, until the end comes forward`() = runTest {
        // given: January 1 would be the next one
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.move("2026-11-01", to = "2027-01-20")
        course.move("2026-12-01", to = "2027-01-01")

        // when
        course.edited()

        // then
        course.unpaid() shouldBe listOf(at("2026-10-01"), at("2027-01-01"), at("2027-01-20"))

        // when: the end moves on, and January's own comes
        course.edited { copy(endDate = at("2027-01-10")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-10-01"), at("2027-01-01"), at("2027-01-01"), at("2027-01-20"))

        // when
        course.edited { copy(endDate = at("2026-12-15")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-10-01"))
    }

    @Test
    fun `a one-time payment moved to another day stays there, until its plan's day changes`() = runTest {
        // given
        val passport = plan(from = "2026-12-12", to = null, every = null)
        passport.move("2026-12-12", to = "2026-12-20")

        // when
        passport.edited { copy(title = NotBlankTrimmedString.unsafe("Passport")) }

        // then
        passport.unpaid() shouldBe listOf(at("2026-12-20"))

        // when
        passport.edited { copy(startDate = at("2026-12-28")) }

        // then
        passport.unpaid() shouldBe listOf(at("2026-12-28"))
    }

    @Test
    fun `a repeating plan with a payment made plans one on its new day, changed to one time`() = runTest {
        // given: December's is paid ahead
        val course = plan(from = "2026-10-01", to = null)
        course.pay("2026-10-01")
        course.pay("2026-12-01")

        // when
        val last = course.edited { copy(interval = null, startDate = at("2026-11-28")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-11-28"))

        // when: moved on its page, then the plan's changed again
        course.move("2026-11-28", to = "2026-10-01")
        last.edited { copy(title = NotBlankTrimmedString.unsafe("Last lesson")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-10-01"))
    }

    @Test
    fun `changed to one time on the day of a payment made, a plan has nothing left to pay, and goes`() = runTest {
        // given: a day picked in the editor is at noon
        val course = plan(from = "2026-10-01", to = null, hour = 9)
        course.pay("2026-10-01", hour = 9)

        // when
        val once = course.edited { copy(interval = null, startDate = at("2026-10-01")) }

        // then
        course.unpaid() shouldBe emptyList()
        course.kept() shouldBe null

        // when: its editor is still open, and another day picked there
        once.edited { copy(startDate = at("2026-12-28")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-12-28"))
    }

    @Test
    fun `changed to one time on the day it started, a plan has its first payment, if it's still to pay`() = runTest {
        // given: one with its first payment made on another day, and one with only the second made
        val course = plan(from = "2026-10-01", to = null)
        course.move("2026-10-01", to = "2026-10-05")
        course.pay("2026-10-05")
        val gym = plan(from = "2026-10-01", to = null)
        gym.pay("2026-11-01")

        // when: each saved again in its editor, still open
        val once = course.edited { copy(interval = null) }
        once.edited()
        gym.edited { copy(interval = null) }.edited()

        // then
        course.unpaid() shouldBe emptyList()
        course.kept() shouldBe null
        gym.unpaid() shouldBe listOf(at("2026-10-01"))

        // when: another day is picked there
        once.edited { copy(startDate = at("2026-12-28")) }

        // then
        course.unpaid() shouldBe listOf(at("2026-12-28"))
    }

    @Test
    fun `a payment made ahead isn't planned again as the end comes forward and goes back`() = runTest {
        // given: December's paid, November's not
        val course = plan(from = "2026-10-01", to = "2027-02-15")
        course.pay("2026-12-01")

        // when
        course.edited { copy(endDate = at("2026-11-15")) }
        course.edited { copy(endDate = at("2027-02-15")) }

        // then
        course.unpaid() shouldBe listOf("2026-10-01", "2026-11-01", "2027-01-01", "2027-02-01").map(::at)
    }

    @Test
    fun `an end that comes forward and goes back brings back only what it took away`() = runTest {
        // given: December's was paid on the 5th, and January's skipped
        val course = plan(from = "2026-10-01", to = "2027-02-15")
        course.move("2026-12-01", to = "2026-12-05")
        course.pay("2026-12-05")
        course.skip("2027-01-01")

        // when
        course.edited { copy(endDate = at("2026-11-15")) }
        course.edited { copy(endDate = at("2027-03-15")) }

        // then
        course.unpaid() shouldBe listOf("2026-10-01", "2026-11-01", "2027-02-01", "2027-03-01").map(::at)
    }

    @Test
    fun `an end that comes forward past nothing left to pay forgets nothing`() = runTest {
        // given: the last one was moved and paid
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.move("2026-12-01", to = "2026-12-05")
        course.pay("2026-12-05")

        // when
        course.edited { copy(endDate = at("2026-11-15")) }
        course.edited { copy(endDate = at("2027-01-15")) }

        // then
        course.unpaid() shouldBe listOf("2026-10-01", "2026-11-01", "2027-01-01").map(::at)
    }

    @Test
    fun `a plan changed further east, where its last payment is a day later, has it once`() = runTest {
        // given: in the evening, so on January 16 in Paris, past the end there
        zone = ZoneId.of("America/New_York")
        val course = plan(from = "2026-10-15", to = "2027-01-15", hour = 20)
        val planned = course.unpaid()

        // when
        zone = ZoneId.of("Europe/Paris")
        course.edited()
        zone = ZoneId.of("America/New_York")
        course.pay("2026-10-15", hour = 20)

        // then
        course.unpaid() shouldBe planned.drop(1)
    }

    @Test
    fun `a plan that ends as it's changed brings back nothing skipped or deleted at the next change`() = runTest {
        // given: nothing left to pay, December's deleted in a version that didn't end the plan
        val course = plan(from = "2026-10-01", to = "2026-12-15")
        course.pay("2026-10-01")
        course.skip("2026-11-01")
        course.loses("2026-12-01")

        // when: it ends with the first change, its editor still open
        course.edited()
        course.kept() shouldBe null
        course.edited()

        // then
        course.unpaid() shouldBe emptyList()
        course.kept() shouldBe null

        // when: it goes on for a month
        course.edited { copy(endDate = at("2027-01-15")) }

        // then
        course.unpaid() shouldBe listOf(at("2027-01-01"))
    }

    @Test
    fun `a daily plan with a payment moved away and back loses none of them`() = runTest {
        // given: 72 planned, one more than that once one is moved and it's changed
        val parking = plan(from = "2026-11-01", to = null, every = IntervalType.DAY)
        parking.move("2026-11-05", to = "2026-11-06")
        parking.edited()

        // when
        parking.move("2026-11-06", to = "2026-11-05")
        parking.edited()
        parking.pay("2026-11-01")

        // then: every day to January 12, once
        parking.unpaid() shouldBe (2L..73L).map { day -> at("2026-10-31").plusSeconds(day * 86_400) }
    }

    @Test
    fun `a daily plan with its last payment moved on plans the days up to there`() = runTest {
        // given
        val parking = plan(from = "2026-11-01", to = null, every = IntervalType.DAY)
        parking.move("2026-11-01", to = "2027-01-20")

        // when
        parking.edited()
        parking.pay("2026-11-02")

        // then
        parking.unpaid().takeLast(3) shouldBe listOf("2027-01-11", "2027-01-12", "2027-01-20").map(::at)
    }

    @Test
    fun `the same start day picked again brings back no payment made, and loses none still to pay`() = runTest {
        // given: made in the morning and in the afternoon, a day picked again being at noon; November's is paid ahead
        listOf(10, 15).forEach { hour ->
            val gym = plan(from = "2026-10-10", to = "2027-01-15", hour = hour)
            gym.pay("2026-11-10", hour = hour)

            // when
            val again = gym.edited { copy(startDate = at("2026-10-10")) }

            // then
            gym.unpaid() shouldBe listOf("2026-10-10", "2026-12-10", "2027-01-10").map(::at)

            // when: once all but the last are paid
            gym.pay("2026-10-10")
            gym.pay("2026-12-10")
            again.edited { copy(startDate = at("2026-10-10", hour)) }

            // then
            gym.unpaid() shouldBe listOf(at("2027-01-10", hour))
        }
    }

    @Test
    fun `a daily plan's start day picked again plans every day after the last one paid, once`() = runTest {
        listOf(0, 10, 23).forEach { hour ->
            // given
            val parking = plan(from = "2026-11-01", to = "2026-11-20", every = IntervalType.DAY, hour = hour)
            parking.pay("2026-11-01", hour = hour)
            parking.pay("2026-11-02", hour = hour)

            // when
            parking.edited { copy(startDate = at("2026-11-01")) }

            // then
            parking.unpaid() shouldBe (3L..20L).map { day -> at("2026-10-31").plusSeconds(day * 86_400) }
        }
    }

    @Test
    fun `payments moved and taken away by an end that comes forward come back once it goes`() = runTest {
        // given: both on the same days of January, the later one past the next one's own
        val rent = plan(from = "2026-11-01", to = null)
        rent.move("2026-12-01", to = "2027-01-03")
        rent.move("2027-01-01", to = "2027-01-05")

        // when
        rent.edited { copy(endDate = at("2026-11-30")) }

        // then
        rent.unpaid() shouldBe listOf(at("2026-11-01"))

        // when
        rent.edited { copy(endDate = null) }

        // then
        rent.unpaid().take(4) shouldBe listOf("2026-11-01", "2026-12-01", "2027-01-01", "2027-02-01").map(::at)
    }

    @Test
    fun `a course's last payment, moved, comes back as its end goes back, and one skipped before it doesn't`() =
        runTest {
            // given
            val course = plan(from = "2026-10-01", to = "2027-01-15")
            course.skip("2026-12-01")
            course.move("2027-01-01", to = "2027-01-10")

            // when
            course.edited { copy(endDate = at("2026-11-15")) }
            course.edited { copy(endDate = at("2027-01-15")) }

            // then
            course.unpaid() shouldBe listOf("2026-10-01", "2026-11-01", "2027-01-01").map(::at)
        }

    @Test
    fun `a payment moved before an end that comes forward isn't planned again on its own day`() = runTest {
        // given: December's is due in November already, and January's in December
        val rent = plan(from = "2026-11-01", to = null)
        rent.move("2026-12-01", to = "2026-11-20")
        rent.move("2027-01-01", to = "2026-12-10")

        // when
        rent.edited { copy(endDate = at("2026-11-30")) }
        rent.edited { copy(endDate = null) }

        // then
        rent.unpaid().take(4) shouldBe listOf("2026-11-01", "2026-11-20", "2027-01-01", "2027-02-01").map(::at)
    }

    @Test
    fun `one payment moved near another one's day doesn't keep that one from coming back`() = runTest {
        // given: October's is due late, nearer to December's own day, and December's is moved too
        val gym = plan(from = "2026-10-10", to = "2026-12-31")
        gym.pay("2026-11-10")
        gym.move("2026-10-10", to = "2026-11-15")
        gym.move("2026-12-10", to = "2026-12-20")

        // when
        gym.edited { copy(endDate = at("2026-11-30")) }
        gym.edited()

        // then
        gym.unpaid() shouldBe listOf("2026-11-15", "2026-12-10").map(::at)
    }

    @Test
    fun `a daily plan's payments moved past its new end come back with the rest, each once`() = runTest {
        // given: the first two days after the end to come, moved onto a later one's
        val parking = plan(from = "2026-11-10", to = null, every = IntervalType.DAY)
        parking.move("2026-11-16", to = "2026-11-20")
        parking.move("2026-11-17", to = "2026-11-20")

        // when
        parking.edited { copy(endDate = at("2026-11-15")) }
        parking.edited { copy(endDate = at("2026-11-25")) }

        // then
        parking.unpaid() shouldBe (0L..15L).map { day -> at("2026-11-10").plusSeconds(day * 86_400) }
    }

    @Test
    fun `a day paid before the start was picked again has no other as the end comes forward and goes back`() = runTest {
        // given: made in the morning, December's paid ahead, a day picked again being at noon, November's moved
        val gym = plan(from = "2026-10-10", to = "2027-01-15", hour = 10)
        gym.pay("2026-12-10", hour = 10)
        val again = gym.edited { copy(startDate = at("2026-10-10")) }
        gym.move("2026-11-10", to = "2026-12-09")

        // when
        again.edited { copy(endDate = at("2026-10-31")) }
        again.edited()

        // then
        gym.unpaid() shouldBe listOf("2026-10-10", "2026-11-10", "2027-01-10").map(::at)
    }
}
