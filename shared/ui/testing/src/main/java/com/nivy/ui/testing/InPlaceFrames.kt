package com.nivy.ui.testing

import org.junit.Assert.assertTrue
import java.awt.image.BufferedImage

/**
 * Checks that these frames, [frameMillis] apart, show the first turn into [rest] where it is, on [rows]: each
 * pixel goes from its old color to its new one without leaving the way between the two, so that one the same
 * in both never changes and nothing blinks, all of them in step; a tenth of a second in, it's on its way, and
 * within [most] ms it's drawn as at rest.
 */
fun List<BufferedImage>.assertTurnsInPlace(
    rest: BufferedImage,
    rows: Iterable<Int> = 0 until rest.height,
    frameMillis: Int = 20,
    most: Int = 300,
) {
    val old = first()
    val start = indexOfFirst { frame -> rows.any { y -> !frame.sameRow(old, y) } }
    assertTrue("something changes", start > 0)
    val shares = drop(start).mapIndexed { i, frame ->
        frame.assertBetween(old, rest, rows, at = (i + 1) * frameMillis)
        frame.shareOf(old, rest, rows)
    }
    shares.zipWithNext().forEachIndexed { i, (before, after) ->
        assertTrue("${(i + 2) * frameMillis} ms in, it goes on: $before, $after", after >= before - Rounding)
    }
    val midway = shares[MidwayMillis / frameMillis - 1]
    assertTrue("$MidwayMillis ms in, it's on its way: %.2f".format(midway), midway in Partly)
    val done = this[(start - 1 + most / frameMillis).coerceAtMost(lastIndex)]
    val left = rows.firstOrNull { y -> !done.sameRow(rest, y) }
    assertTrue("$most ms in, it's drawn as at rest, but for row $left", left == null)
}

/** The first of these frames where [rows] differ from the first frame's, or -1. */
fun List<BufferedImage>.firstChange(rows: Iterable<Int>): Int =
    indexOfFirst { frame -> rows.any { y -> !frame.sameRow(first(), y) } }

/** Whether row [y] is [other]'s, pixel for pixel. */
fun BufferedImage.sameRow(other: BufferedImage, y: Int): Boolean = row(y).contentEquals(other.row(y))

private fun BufferedImage.row(y: Int): IntArray = getRGB(0, y, width, 1, null, 0, width)

private fun BufferedImage.assertBetween(old: BufferedImage, rest: BufferedImage, rows: Iterable<Int>, at: Int) {
    val past = rows.flatMap { y ->
        val pixels = row(y)
        val from = old.row(y)
        val to = rest.row(y)
        pixels.indices.filter { x -> pixels[x].past(from[x], to[x]) > RoundingLevels }.map { x -> x to y }
    }
    val most = rows.count() * width / EdgePixelsIn
    assertTrue("$at ms in, ${past.size} pixels leave their two colors, from ${past.firstOrNull()}", past.size <= most)
}

// How far this color is out of the way between two others, in the channel furthest from it.
private fun Int.past(from: Int, to: Int): Int = Channels.maxOf { shift ->
    val channel = channel(shift)
    val ends = listOf(from.channel(shift), to.channel(shift))
    maxOf(ends.min() - channel, channel - ends.max())
}

// How far these rows have come from [old] to [rest], of the whole way, over the pixels that go any.
private fun BufferedImage.shareOf(old: BufferedImage, rest: BufferedImage, rows: Iterable<Int>): Double {
    var come = 0L
    var way = 0L
    rows.forEach { y ->
        val from = old.row(y)
        val to = rest.row(y)
        row(y).forEachIndexed { x, pixel ->
            val wayOf = colorDistance(to[x], from[x])
            if (wayOf > Channels.size * RoundingLevels) {
                come += colorDistance(pixel, from[x])
                way += wayOf
            }
        }
    }
    return come.toDouble() / way
}

private fun Int.channel(shift: Int) = this shr shift and FullChannel

private val Channels = listOf(16, 8, 0)
private const val FullChannel = 0xFF

// How far a color drawn as the sum of two shares can be off by rounding, in a channel's levels, and what that
// can come to over the rows. A curve's edge is smoothed a little differently in a layer: one pixel in so many.
private const val RoundingLevels = 4
private const val EdgePixelsIn = 20_000
private const val Rounding = 0.02

private const val MidwayMillis = 100
private val Partly = 0.05..0.95
