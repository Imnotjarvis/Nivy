package com.nivy.ui.testing

import org.junit.Assert.assertTrue
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * Checks that these frames, [frameMillis] apart, show the first turn into [rest] where it is, on [rows]: each
 * pixel goes from its old color to its new one without leaving the way between the two, so that one the same
 * in both never changes and nothing blinks, all of them in step; a tenth of a second in, it's on its way, and
 * within [most] ms it's drawn as at rest.
 */
fun List<BufferedImage>.assertTurnsInPlace(
    rest: BufferedImage,
    rows: Iterable<Int> = 0 until rest.height,
    frameMillis: Int = FrameMillis,
    most: Int = SettledMillis,
) {
    val start = firstChange(rows)
    assertTrue("something changes", start > 0)
    val from = rows.map { y -> first().row(y) }
    val to = rows.map { y -> rest.row(y) }
    val shares = drop(start).mapIndexed { i, frame ->
        val drawn = rows.map { y -> frame.row(y) }
        assertBetween(drawn, from, to, rows, at = (i + 1) * frameMillis)
        shareOf(drawn, from, to) { old, new -> colorDistance(new, old) > ChannelCount * RoundingLevels }
    }
    shares.zipWithNext().forEachIndexed { i, (before, after) ->
        assertTrue("${(i + 2) * frameMillis} ms in, it goes on: $before, $after", after >= before - Rounding)
    }
    val midway = shares[MidwayMillis / frameMillis - 1]
    assertTrue("$MidwayMillis ms in, it's on its way: %.2f".format(midway), midway in Partly)
    val done = after(start, most, frameMillis)
    val left = rows.firstOrNull { y -> !done.sameRow(rest, y) }
    assertTrue("$most ms in, it's drawn as at rest, but for row $left", left == null)
}

/**
 * Checks that in these frames, [frameMillis] apart, a list's [rows] turn into [rest]'s where they are, one
 * month's fading out over the [page]'s color as the other's fade in over it, so that no color is drawn but
 * between theirs and the page's. A tenth of a second in they've come as far as what changes [beside] them, no
 * frame taking them most of the way, and within 300 ms they're as at rest.
 */
fun List<BufferedImage>.assertRowsFadeInPlace(
    rest: BufferedImage,
    page: Int,
    rows: IntRange,
    beside: IntRange = rows,
    frameMillis: Int = FrameMillis,
) {
    val old = first()
    val change = firstChange(rows)
    assertTrue("the rows change", change > 0)
    val astray = subList(change, change + SettledMillis / frameMillis).map { it.astray(old, rest, page, rows) }
    val edges = rows.count() * rest.width / EdgePixelsIn
    assertTrue("pixels drawn where neither month has them: $astray", astray.all { it <= edges })
    val steps = subList(change - 1, change + SettledMillis / frameMillis).map { it.come(old, rest, page, rows) }
    assertTrue("they never jump: $steps", steps.zipWithNext().all { (before, after) -> after - before < Jump })
    val midway = after(change, MidwayMillis, frameMillis)
    val come = midway.come(old, rest, page, rows)
    assertTrue("$MidwayMillis ms in, the rows are on their way: %.2f".format(come), come in Partly)
    val others = midway.come(old, rest, page, beside)
    assertTrue("they're as far as what's beside them: %.2f, %.2f".format(come, others), abs(come - others) < Alike)
    val done = after(change, SettledMillis, frameMillis)
    val left = rows.firstOrNull { y -> !done.sameRow(rest, y) }
    assertTrue("$SettledMillis ms in, the rows are drawn as at rest, but for row $left", left == null)
}

/** How many pixels of [rows] have a color that isn't between [old]'s, [rest]'s and the [page]'s. */
fun BufferedImage.astray(old: BufferedImage, rest: BufferedImage, page: Int, rows: IntRange): Int = rows.sumOf { y ->
    val from = old.row(y)
    val to = rest.row(y)
    val drawn = row(y)
    drawn.indices.count { x -> drawn[x].past(from[x], to[x], page) > RoundingLevels }
}

/**
 * How far [rows] have come from [old] to [rest], of the whole way, over the pixels where one of the two has
 * nothing on the [page].
 */
fun BufferedImage.come(old: BufferedImage, rest: BufferedImage, page: Int, rows: IntRange): Double =
    shareOf(rows.map { row(it) }, rows.map { old.row(it) }, rows.map { rest.row(it) }) { from, to ->
        from != to && (from == page || to == page)
    }

/** The first of these frames where [rows] differ from the first frame's, or -1. */
fun List<BufferedImage>.firstChange(rows: Iterable<Int>): Int =
    indexOfFirst { frame -> rows.any { y -> !frame.sameRow(first(), y) } }

/**
 * The frame [millis] into a change that first shows on the one at [index], or what was read off it, with
 * [frameMillis] from a frame to the next; the last one once they're over.
 */
fun <T> List<T>.after(index: Int, millis: Int, frameMillis: Int = FrameMillis): T =
    this[(index - 1 + millis / frameMillis).coerceAtMost(lastIndex)]

/** Whether this frame is [other], pixel for pixel, on [rows] and [columns]: all of it, unless told which. */
fun BufferedImage.same(
    other: BufferedImage,
    rows: IntRange = 0 until height,
    columns: IntRange = 0 until width,
): Boolean = pixels(rows, columns).contentEquals(other.pixels(rows, columns))

/** Whether row [y] is [other]'s, pixel for pixel. */
fun BufferedImage.sameRow(other: BufferedImage, y: Int): Boolean = same(other, rows = y..y)

/** The most ink among [rows]: the color furthest from the [page]'s. */
fun BufferedImage.ink(rows: Iterable<Int>, page: Int): Double =
    rows.maxOf { y -> row(y).maxOf { colorDistance(it, page) } }.toDouble()

/** The last row anything is drawn on, over the [page]'s color. */
fun BufferedImage.lastInk(page: Int): Int = (height - 1 downTo 0).first { y -> row(y).any { it != page } }

private fun BufferedImage.row(y: Int): IntArray = pixels(y..y, 0 until width)

private fun BufferedImage.pixels(rows: IntRange, columns: IntRange): IntArray {
    val width = columns.last - columns.first + 1
    val height = rows.last - rows.first + 1
    return getRGB(columns.first, rows.first, width, height, null, 0, width)
}

// Checks that the pixels [drawn] on [rows], [at] ms in, are on the way between [from]'s and [to]'s.
private fun assertBetween(
    drawn: List<IntArray>,
    from: List<IntArray>,
    to: List<IntArray>,
    rows: Iterable<Int>,
    at: Int,
) {
    var past = 0
    var first: Pair<Int, Int>? = null
    rows.forEachIndexed { i, y ->
        for (x in drawn[i].indices) {
            if (drawn[i][x].past(from[i][x], to[i][x]) > RoundingLevels) {
                past++
                first = first ?: (x to y)
            }
        }
    }
    val most = drawn.sumOf { it.size } / EdgePixelsIn
    assertTrue("$at ms in, $past pixels leave their two colors, from $first", past <= most)
}

// How far the pixels [drawn] have come from [from]'s colors to [to]'s, of the whole way, over those that [count].
private inline fun shareOf(
    drawn: List<IntArray>,
    from: List<IntArray>,
    to: List<IntArray>,
    count: (from: Int, to: Int) -> Boolean,
): Double {
    var come = 0L
    var way = 0L
    for (i in drawn.indices) {
        for (x in drawn[i].indices) {
            if (count(from[i][x], to[i][x])) {
                come += colorDistance(drawn[i][x], from[i][x])
                way += colorDistance(to[i][x], from[i][x])
            }
        }
    }
    return come.toDouble() / way
}

// How far this color is out of the way between the others, in the channel furthest from it.
private fun Int.past(a: Int, b: Int, c: Int = b): Int =
    maxOf(channelPast(Red, a, b, c), channelPast(Green, a, b, c), channelPast(Blue, a, b, c))

private fun Int.channelPast(shift: Int, a: Int, b: Int, c: Int): Int {
    val channel = channel(shift)
    val least = minOf(a.channel(shift), b.channel(shift), c.channel(shift))
    val most = maxOf(a.channel(shift), b.channel(shift), c.channel(shift))
    return maxOf(least - channel, channel - most)
}

// The motion tests draw 50 frames a second.
private const val FrameMillis = 20

// How far a color drawn as the sum of two shares can be off by rounding, in a channel's levels, and what that
// can come to over the rows. A curve's edge is smoothed a little differently in a layer: one pixel in so many.
private const val ChannelCount = 3
private const val RoundingLevels = 4
private const val EdgePixelsIn = 20_000
private const val Rounding = 0.02

// A change's times, in ms: on its way, and over.
private const val MidwayMillis = 100
private const val SettledMillis = 300

// How much of the way counts as part of it.
private val Partly = 0.05..0.95

// How much of the way is more than a frame takes at the change's fastest.
private const val Jump = 0.35

// How far apart two parts' shares of their way can be and still be in step.
private const val Alike = 0.1
