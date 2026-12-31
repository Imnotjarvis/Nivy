package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** A plan whose start moves, or that repeats more or less often, plans nothing paid or skipped a second time. */
class NewDatesPlanTest : PlanTest() {
    @Test
    fun `an automatic plan paid this month and moved to a later day pays nothing as the app opens`() = runTest {
        listOf("05", "11").forEach { day ->
            // given: June to November paid by itself
            val rent = plan(from = "2026-06-01", to = null).edited { copy(automatic = true) }
            opens()

            // when
            rent.edited { copy(startDate = at("2026-06-$day")) }
            opens()

            // then
            rent.paid().size shouldBe 6
            rent.unpaid().take(2) shouldBe listOf(at("2026-12-$day"), at("2027-01-$day"))
        }
    }

    @Test
    fun `moved a few days earlier, a plan has its next payment as many days earlier`() = runTest {
        // given: December's is next
        val rent = plan(from = "2026-06-01", to = null)
        rent.payAllDue()

        // when
        rent.edited { copy(startDate = at("2026-05-28")) }

        // then
        rent.unpaid().take(2) shouldBe listOf("2026-11-28", "2026-12-28").map(::at)
    }

    @Test
    fun `none of the payments skipped comes back as the start moves`() = runTest {
        mapOf(
            "2026-06-05" to "2026-12-05",
            "2026-06-11" to "2026-12-11",
            "2026-05-28" to "2026-11-28",
            "2026-05-10" to "2026-12-10",
            "2026-01-05" to "2026-12-05",
        ).forEach { (start, next) ->
            // given
            val gym = plan(from = "2026-06-01", to = null)
            listOf("2026-06-01", "2026-07-01", "2026-08-01", "2026-09-01", "2026-10-01", "2026-11-01")
                .forEach { gym.skip(it) }

            // when
            gym.edited { copy(startDate = at(start)) }

            // then
            gym.unpaid().first() shouldBe at(next)
        }
    }

    @Test
    fun `a weekly plan moved to a later weekday pays nothing twice in the week that's running`() = runTest {
        // given: Mondays, today being Sunday, November 15
        mapOf("2026-06-05" to "2026-11-20", "2026-06-07" to "2026-11-22").forEach { (start, next) ->
            val cleaning = plan(from = "2026-06-01", to = null, every = IntervalType.WEEK)
                .edited { copy(automatic = true) }
            opens()

            // when: Fridays, then Sundays
            cleaning.edited { copy(startDate = at(start)) }
            opens()

            // then
            cleaning.paid().last().time shouldBe at("2026-11-09")
            cleaning.unpaid().first() shouldBe at(next)
        }
    }

    @Test
    fun `monthly changed to every two months, a plan goes on after what was paid and skipped`() = runTest {
        // given: August to November skipped
        val water = plan(from = "2026-06-01", to = null)
        water.payAll("2026-06-01", "2026-07-01")
        listOf("2026-08-01", "2026-09-01", "2026-10-01", "2026-11-01").forEach { water.skip(it) }

        // when
        water.edited { every(IntervalType.MONTH, 2) }

        // then
        water.unpaid().take(2) shouldBe listOf("2026-12-01", "2027-02-01").map(::at)
    }

    @Test
    fun `weekly changed to monthly, a plan has its next payment however soon after the last one`() = runTest {
        // given: Fridays, paid up to November 27, four days before December 1
        val lessons = plan(from = "2026-05-01", to = null, every = IntervalType.WEEK)
        lessons.unpaid().filter { it <= at("2026-11-27") }.forEach { pay(lessons.payment(it)) }

        // when
        lessons.edited { every(IntervalType.MONTH) }

        // then
        lessons.unpaid().take(2) shouldBe listOf("2026-12-01", "2027-01-01").map(::at)
    }

    @Test
    fun `repeated more often, a plan goes on with the next day still to come, and has nothing more due`() = runTest {
        // given: November's rent and this year's insurance paid
        val rent = plan(from = "2026-06-01", to = null).edited { copy(automatic = true) }
        val insurance = plan(from = "2025-01-10", to = null, every = IntervalType.YEAR)
            .edited { copy(automatic = true) }
        opens()

        // when: Mondays, and every month
        rent.edited { every(IntervalType.WEEK) }
        insurance.edited { every(IntervalType.MONTH) }
        opens()

        // then
        rent.paid().size shouldBe 6
        rent.unpaid().take(2) shouldBe listOf("2026-11-16", "2026-11-23").map(::at)
        insurance.paid().size shouldBe 2
        insurance.unpaid().take(2) shouldBe listOf("2026-12-10", "2027-01-10").map(::at)
    }

    @Test
    fun `repeated more often from an earlier day, a plan has nothing more due`() = runTest {
        // given
        val rent = plan(from = "2026-06-01", to = null)
        rent.payAllDue()

        // when: in one save
        rent.edited { every(IntervalType.WEEK).copy(startDate = at("2026-05-25")) }

        // then
        rent.unpaid().first() shouldBe at("2026-11-16")
    }

    @Test
    fun `a new start still to come has its payment, unless it's just after the last one made`() = runTest {
        // given: November's paid, for one plan December's too, and this week's is skipped for another
        val rent = plan(from = "2026-06-01", to = null)
        val gym = plan(from = "2026-12-01", to = null)
        val cleaning = plan(from = "2026-06-01", to = null, every = IntervalType.WEEK)
        listOf(rent, cleaning).forEach { it.payAllDue() }
        gym.payAll("2026-12-01")
        cleaning.skip("2026-11-16")

        // when: the rent every week, first where it started and then from tomorrow
        rent.edited { every(IntervalType.WEEK) }.edited { copy(startDate = at("2026-11-16")) }
        gym.edited { copy(startDate = at("2026-12-05")) }
        cleaning.edited { copy(startDate = at("2026-11-18")) }

        // then
        rent.unpaid().take(2) shouldBe listOf("2026-11-16", "2026-11-23").map(::at)
        gym.unpaid().first() shouldBe at("2027-01-05")
        cleaning.unpaid().first() shouldBe at("2026-11-18")
    }

    @Test
    fun `a new start months after the last payment has its own, however seldom the plan repeats`() = runTest {
        val picked = listOf("2026-11-20", "2026-12-15", "2027-01-05")
        listOf(
            // given: last paid on July 10 and October 10, one of each for the first time
            Triple("2025-07-10", 12, picked),
            Triple("2026-07-10", 12, picked),
            Triple("2026-01-10", 3, picked),
            Triple("2026-10-10", 3, picked),
        ).forEach { (from, months, starts) ->
            starts.forEach { start ->
                val insurance = plan(from, to = null, n = months)
                insurance.payAllDue()

                // when
                val moved = insurance.edited { copy(startDate = at(start)) }

                // then
                insurance.unpaid().first() shouldBe at(start)

                // when
                moved.edited { every(IntervalType.YEAR, 2) }

                // then
                insurance.unpaid().first() shouldBe at(start)
            }
        }
    }

    @Test
    fun `a yearly plan's new start, due today, stays due as it moves to a day gone by`() = runTest {
        // given
        val insurance = plan(from = "2026-07-10", to = null, every = IntervalType.YEAR)
        insurance.payAllDue()
        val moved = insurance.edited { copy(startDate = at("2026-11-15")) }

        // when
        moved.edited { copy(startDate = at("2026-11-12")) }

        // then
        insurance.unpaid().take(2) shouldBe listOf("2026-11-12", "2027-11-12").map(::at)
    }

    @Test
    fun `a yearly plan just paid, or moved to a day gone by, isn't paid again this year`() = runTest {
        // given: one paid ahead on December 1, and two in July, one of them by itself
        val insurance = plan(from = "2026-12-01", to = null, every = IntervalType.YEAR)
        insurance.pay("2026-12-01")
        val licence = plan(from = "2026-07-10", to = null, every = IntervalType.YEAR)
        licence.payAllDue()
        val domain = plan(from = "2025-07-10", to = null, every = IntervalType.YEAR).edited { copy(automatic = true) }
        opens()

        // when: one tried from next year first, then one-time, and one from today
        insurance.edited { copy(startDate = at("2026-12-20")) }
        licence.edited { copy(startDate = at("2027-01-05")) }
            .edited { every(null).copy(startDate = at("2026-07-10")) }
            .edited { every(IntervalType.YEAR).copy(startDate = at("2026-08-20")) }
        domain.edited { copy(startDate = at("2026-11-15")) }.edited { copy(startDate = at("2025-08-20")) }
        opens()

        // then
        insurance.unpaid().first() shouldBe at("2027-12-20")
        listOf(licence, domain).forEach { it.unpaid().first() shouldBe at("2027-08-20") }
    }

    @Test
    fun `a yearly plan moved by a week isn't paid again this year`() = runTest {
        mapOf("2025-05-17" to "2027-05-17", "2025-05-03" to "2027-05-03").forEach { (start, next) ->
            // given
            val insurance = plan(from = "2025-05-10", to = null, every = IntervalType.YEAR)
            insurance.payAllDue()

            // when
            insurance.edited { copy(startDate = at(start)) }

            // then
            insurance.unpaid().first() shouldBe at(next)
        }
    }

    @Test
    fun `a start moved keeps what's still due, and not the payment made ahead after it`() = runTest {
        // given: November's paid, October's not
        val rent = plan(from = "2026-09-01", to = null)
        rent.payAll("2026-09-01", "2026-11-01")

        // when
        rent.edited { copy(startDate = at("2026-09-05")) }

        // then
        rent.unpaid().take(2) shouldBe listOf("2026-10-05", "2026-12-05").map(::at)
    }

    @Test
    fun `a payment put off by hand stays due as the start moves, and one made late isn't December's`() = runTest {
        // given: November's put off to the 28th in both, and paid in one
        val rent = plan(from = "2026-10-01", to = null)
        val gym = plan(from = "2026-10-01", to = null)
        listOf(rent, gym).forEach { plan ->
            plan.pay("2026-10-01")
            plan.move("2026-11-01", to = "2026-11-28")
        }
        gym.pay("2026-11-28")

        // when
        rent.edited { copy(startDate = at("2026-10-05")) }
        gym.edited { copy(startDate = at("2026-10-05")) }

        // then
        rent.unpaid().take(2) shouldBe listOf("2026-11-05", "2026-12-05").map(::at)
        gym.unpaid().take(2) shouldBe listOf("2026-12-05", "2027-01-05").map(::at)
    }

    @Test
    fun `moved to before its first payment, still due, a plan has nothing more due than that one`() = runTest {
        mapOf("2026-01-01" to "01", "2026-01-05" to "05").forEach { (start, day) ->
            // given: October's and November's paid, September's not
            val rent = plan(from = "2026-09-01", to = null)
            rent.payAll("2026-10-01", "2026-11-01")

            // when
            rent.edited { copy(startDate = at(start)) }

            // then
            rent.unpaid().take(2) shouldBe listOf("2026-09-$day", "2026-12-$day").map(::at)
        }
    }

    @Test
    fun `a new start since the last payment has its own, though its day has gone by`() = runTest {
        // given: November's is due on the 25th
        mapOf(
            "2026-11-14" to "2026-11-14",
            "2026-11-10" to "2026-11-10",
            "2026-11-05" to "2026-12-05",
            "2026-01-14" to "2026-11-14",
            // Twenty days later than it was: October's payment, made, was for November 14.
            "2026-02-14" to "2026-12-14",
        ).forEach { (start, next) ->
            val rent = plan(from = "2026-01-25", to = null)
            rent.payAllDue()

            // when
            rent.edited { copy(startDate = at(start)) }

            // then
            rent.unpaid().first() shouldBe at(next)
        }
    }

    @Test
    fun `moved half a month earlier, a plan keeps its next payment, whether its day has gone by or not`() = runTest {
        // given: the one's next is on November 25, the other's on December 1
        val rent = plan(from = "2026-06-25", to = null)
        val gym = plan(from = "2026-06-01", to = null)
        listOf(rent, gym).forEach { it.payAllDue() }

        // when
        rent.edited { copy(startDate = at("2026-06-10")) }
        gym.edited { copy(startDate = at("2026-05-16")) }

        // then
        rent.unpaid().take(2) shouldBe listOf("2026-11-10", "2026-12-10").map(::at)
        gym.unpaid().take(2) shouldBe listOf("2026-11-16", "2026-12-16").map(::at)
    }

    @Test
    fun `a start moved ahead and then back pays nothing a second time, nor what was skipped`() = runTest {
        listOf("2026-12-05", "2027-12-01").forEach { ahead ->
            mapOf("2026-06-05" to "2026-12-05", "2026-06-01" to "2026-12-01").forEach { (start, next) ->
                // given: August's skipped
                val rent = plan(from = "2026-06-01", to = null)
                rent.skip("2026-08-01")
                val automatic = rent.edited { copy(automatic = true) }
                opens()

                // when: saved at each change
                automatic.edited { copy(startDate = at(ahead)) }.edited { copy(startDate = at(start)) }
                opens()

                // then
                rent.paid().size shouldBe 5
                rent.unpaid().first() shouldBe at(next)
            }
        }
    }

    @Test
    fun `made one-time and to repeat again, a plan pays nothing a second time, nor what was skipped`() = runTest {
        listOf("2026-06-01", "2026-11-20").forEach { once ->
            mapOf("2026-06-05" to "2026-12-05", "2026-06-01" to "2026-12-01").forEach { (start, next) ->
                // given: August's skipped
                val rent = plan(from = "2026-06-01", to = null)
                rent.skip("2026-08-01")
                val automatic = rent.edited { copy(automatic = true) }
                opens()

                // when: saved at each change
                automatic.edited { every(null).copy(startDate = at(once)) }
                    .edited { every(IntervalType.MONTH).copy(startDate = at(start)) }
                opens()

                // then
                rent.paid().size shouldBe 5
                rent.unpaid().first() shouldBe at(next)
            }
        }
    }

    @Test
    fun `a start moved months away goes on after what was paid, or from its own day`() = runTest {
        mapOf(
            "2026-01-01" to "2026-12-01",
            "2026-09-05" to "2026-12-05",
            "2026-11-20" to "2026-11-20",
            "2027-03-10" to "2027-03-10",
        ).forEach { (start, next) ->
            // given
            val rent = plan(from = "2026-06-01", to = null)
            rent.payAllDue()

            // when
            rent.edited { copy(startDate = at(start)) }

            // then
            rent.unpaid().first() shouldBe at(next)
        }
    }

    @Test
    fun `with nothing paid or skipped yet, a plan starts on its new day`() = runTest {
        listOf("2026-05-20", "2026-06-20", "2026-08-10", "2027-02-01").forEach { start ->
            // given
            val rent = plan(from = "2026-06-01", to = null)

            // when
            val moved = rent.edited { copy(startDate = at(start)) }

            // then
            rent.unpaid().first() shouldBe at(start)

            // when
            moved.edited { every(IntervalType.WEEK) }

            // then
            rent.unpaid().first() shouldBe at(start)
        }
    }

    @Test
    fun `other days tried and the old one picked again, a plan's next payment is the one it was`() = runTest {
        // given
        val rent = plan(from = "2026-06-01", to = null)
        val cleaning = plan(from = "2026-06-01", to = null, every = IntervalType.WEEK)
        listOf(rent, cleaning).forEach { it.payAllDue() }

        // when: saved at each change
        listOf("2026-06-10", "2026-06-20", "2026-06-01").forEach { day -> rent.edited { copy(startDate = at(day)) } }
        listOf("2026-06-05", "2026-06-01").forEach { day -> cleaning.edited { copy(startDate = at(day)) } }

        // then
        rent.unpaid().first() shouldBe at("2026-12-01")
        cleaning.unpaid().first() shouldBe at("2026-11-16")
    }

    @Test
    fun `another interval tried and the old one picked again, a plan's next payment is the one it was`() = runTest {
        // given: the gym's first payment is its only one
        val rent = plan(from = "2026-06-01", to = null)
        val gym = plan(from = "2026-11-01", to = null)
        val cleaning = plan(from = "2026-06-01", to = null, every = IntervalType.WEEK)
        listOf(rent, gym, cleaning).forEach { it.payAllDue() }

        // when: saved at each change
        rent.edited { every(IntervalType.YEAR) }.edited { every(IntervalType.MONTH) }
        gym.edited { every(IntervalType.YEAR) }.edited { every(IntervalType.MONTH) }
        cleaning.edited { every(IntervalType.MONTH) }.edited { every(IntervalType.WEEK) }

        // then
        listOf(rent, gym).forEach { it.unpaid().first() shouldBe at("2026-12-01") }
        cleaning.unpaid().first() shouldBe at("2026-11-16")
    }

    @Test
    fun `another interval tried and another start picked, an automatic plan pays nothing as the app opens`() = runTest {
        // given
        val rent = plan(from = "2026-06-01", to = null).edited { copy(automatic = true) }
        opens()

        // when: saved at each change
        rent.edited { every(IntervalType.YEAR) }
            .edited { every(IntervalType.MONTH).copy(startDate = at("2026-07-05")) }
        opens()

        // then
        rent.paid().size shouldBe 6
        rent.unpaid().first() shouldBe at("2026-12-05")
    }

    @Test
    fun `a start moved twice plans nothing just after the last payment made`() = runTest {
        // given: every two months, last paid on October 25
        val gas = plan(from = "2026-06-25", to = null, n = 2)
        gas.payAllDue()

        // when: a month later, then two days after the first one
        listOf("2026-07-25", "2026-06-27").forEach { day -> gas.edited { copy(startDate = at(day)) } }

        // then
        gas.unpaid().first() shouldBe at("2026-12-27")
    }

    @Test
    fun `payments skipped stay so as a plan paid months before moves again`() = runTest {
        // given: paid in June and July, started again in October, and skipped since
        val gym = plan(from = "2026-06-01", to = null)
        gym.payAll("2026-06-01", "2026-07-01")
        val again = gym.edited { copy(startDate = at("2026-10-20")) }
        gym.skip("2026-10-20")
        gym.skip("2026-11-20")

        // when
        again.edited { copy(startDate = at("2026-10-25")) }

        // then
        gym.unpaid().first() shouldBe at("2026-12-25")
    }

    @Test
    fun `a payment skipped ahead doesn't come back as its plan repeats more often`() = runTest {
        // given
        val lessons = plan(from = "2026-12-01", to = null)
        lessons.skip("2026-12-01")

        // when: Tuesdays
        lessons.edited { every(IntervalType.WEEK) }

        // then
        lessons.unpaid().first() shouldBe at("2026-12-08")
    }

    @Test
    fun `a payment skipped after the start moved doesn't come back as it moves again`() = runTest {
        // given: moved from the 1st to the 28th, the next one is skipped
        val rent = plan(from = "2026-10-01", to = null)
        rent.payAll("2026-10-01", "2026-11-01")
        val moved = rent.edited { copy(startDate = at("2026-09-28")) }
        rent.skip("2026-11-28")

        // when
        moved.edited { copy(startDate = at("2026-10-01")) }

        // then
        rent.unpaid().first() shouldBe at("2027-01-01")
    }

    @Test
    fun `another amount, title or account changes none of a plan's dates`() = runTest {
        // given: one paid, one skipped and one put off
        val savings = account("Savings")
        val rent = plan(from = "2026-06-01", to = null)
        rent.pay("2026-06-01")
        rent.skip("2026-07-01")
        rent.move("2026-08-01", to = "2026-08-20")
        val dates = rent.unpaid()

        // when
        rent.edited { copy(amount = PositiveDouble.unsafe(30.0)) }
            .edited { copy(title = NotBlankTrimmedString.unsafe("Rent")) }
            .edited { copy(account = savings.id) }

        // then
        rent.unpaid() shouldBe dates
    }

    @Test
    fun `a one-time plan made to repeat goes on after its payment, or has it still to pay`() = runTest {
        // given: one still to pay, and one paid with its editor still open
        val dentist = plan(from = "2026-11-28", to = null, every = null)
        val course = plan(from = "2026-10-01", to = null)
        course.pay("2026-10-01")
        val once = course.edited { every(null) }

        // when
        once.edited { every(IntervalType.MONTH) }
        dentist.edited { every(IntervalType.WEEK).copy(startDate = at("2026-11-02")) }

        // then
        course.unpaid().first() shouldBe at("2026-11-01")
        dentist.unpaid().first() shouldBe at("2026-11-02")
    }

    private suspend fun PlannedPaymentRule.payAllDue() =
        unpaid().filter { it < at("2026-11-15") }.forEach { pay(payment(it)) }

    private suspend fun PlannedPaymentRule.payAll(vararg dates: String) = dates.forEach { pay(it) }

    private fun PlannedPaymentRule.every(type: IntervalType?, n: Int = 1): PlannedPaymentRule =
        copy(interval = type?.let { PlannedPaymentInterval(PositiveInt.unsafe(n), it) })
}
