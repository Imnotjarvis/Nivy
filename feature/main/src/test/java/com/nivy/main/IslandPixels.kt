package com.nivy.main

import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.runs
import java.awt.image.BufferedImage

// What the island's tests measure on a frame: boxes of a color, and the runs of ink along a band.

/** Pixels' bounds, inclusive. */
internal class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right + 1 - left
    val height get() = bottom + 1 - top

    override fun toString() = "($left, $top)-($right, $bottom)"
}

/** The bounds of the pixels in [xs] and [ys] that are [inside], or null if there are none. */
internal fun BufferedImage.bounds(xs: IntRange, ys: IntRange, inside: (Int) -> Boolean): Bounds? {
    var left = Int.MAX_VALUE
    var right = Int.MIN_VALUE
    var top = Int.MAX_VALUE
    var bottom = Int.MIN_VALUE
    for (y in ys) {
        for (x in xs) {
            if (inside(getRGB(x, y))) {
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
    }
    return if (left > right) null else Bounds(left, top, right, bottom)
}

/** A run of columns with ink, and the rows its ink spans. */
internal class InkRun(val first: Int, val last: Int, val top: Int, val bottom: Int) {
    val width get() = last + 1 - first
    val height get() = bottom + 1 - top
    val center get() = (first + last + 1) / 2.0

    override fun toString() = "$first..$last"
}

/**
 * Along the band [ys], the runs of the columns in [xs] with ink, pixels far from [background],
 * joined where they're [join] columns apart or closer: those whose ink spans more than [tallerThan]
 * rows.
 */
internal fun BufferedImage.inkRuns(
    xs: IntRange,
    ys: IntRange,
    background: Int,
    join: Int,
    tallerThan: Int = 0,
): List<InkRun> {
    val columns = xs.mapNotNull { x ->
        val ink = ys.filter { y -> colorDistance(getRGB(x, y), background) > Ink }
        if (ink.isEmpty()) null else Triple(x, ink.first(), ink.last())
    }
    val byX = columns.associateBy { it.first }
    val joined = mutableListOf<IntRange>()
    columns.map { it.first }.runs().forEach { run ->
        val last = joined.lastOrNull()
        if (last != null && run.first - last.last <= join) {
            joined[joined.lastIndex] = last.first..run.last
        } else {
            joined += run
        }
    }
    return joined.map { run ->
        val inRun = run.mapNotNull { byX[it] }
        InkRun(run.first, run.last, top = inRun.minOf { it.second }, bottom = inRun.maxOf { it.third })
    }.filter { it.height > tallerThan }
}

// Channels' sum away from what's behind that's ink, an icon's or a letter's, not its edges' blend
// nor a tab's tint.
private const val Ink = 150
