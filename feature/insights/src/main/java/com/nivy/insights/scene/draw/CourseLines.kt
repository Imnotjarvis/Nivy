package com.nivy.insights.scene.draw

import com.nivy.insights.scene.ScenePart.Course

/**
 * What a course draws, worked out apart from it: what's added up by each month, from now, 0, to its last, in its
 * [main] line and, where there's something to set that against, in the one of things [asNow].
 *
 * @property mainName what the main line is of.
 * @property nowName what the other line is of; null without one.
 */
internal class CourseLines(
    val mainName: String,
    val main: List<Double>,
    val nowName: String? = null,
    val asNow: List<Double>? = null,
) {
    /** How much more it comes to by the last month than with nothing changed, or less, below zero. */
    val more: Double? = asNow?.let { main.last() - it.last() }

    /** The lowest either line goes, or 0 where both stay above it, as where something comes in now. */
    val low: Double = minOf(0.0, (main + asNow.orEmpty()).min())

    /** The highest either line goes, or 0, and over the lowest also where both stay at 0. */
    val high: Double = maxOf(0.0, (main + asNow.orEmpty()).max()).let { if (it > low) it else low + 1 }
}

/**
 * The lines of this course: what's tried against things as now; with no trial, what happens once against things
 * without it; and with neither, things as now alone. What happens now is where its line starts.
 */
internal fun Course.lines(): CourseLines {
    fun addedUp(line: Course.Line, once: Course.Once? = null): List<Double> = List(months + 1) { month ->
        line.eachMonth * month + if (once != null && month >= once.month) once.amount else 0.0
    }
    val now = now
    val tried = tried ?: return checkNotNull(now) { "A course of nothing" }.let {
        if (once == null) {
            CourseLines(it.label, addedUp(it))
        } else {
            CourseLines(once.label, addedUp(it, once), it.label, addedUp(it))
        }
    }
    return CourseLines(tried.label, addedUp(tried, once), now?.label, now?.let { addedUp(it) })
}

/**
 * The months named under a course of that many, the last one always, a month in [every] before it: none as near
 * to the last as less than that.
 */
internal fun namedMonths(months: Int, every: Int): List<Int> =
    (1..months).filter { it == months || (it % every == 0 && months - it >= every) }

/** Every how many of a course's months one is named, the closest that [fits], going by how long it is. */
internal fun namedEvery(months: Int, fits: (every: Int) -> Boolean): Int {
    val usual = when {
        months > MonthsInYear -> HalfAYear
        months > HalfAYear -> Quarter
        else -> 1
    }
    return Gaps.filter { it >= usual }.firstOrNull(fits) ?: months
}

private const val Quarter = 3
private const val HalfAYear = 6
private const val MonthsInYear = 12

private val Gaps = listOf(1, 2, Quarter, HalfAYear, MonthsInYear)
