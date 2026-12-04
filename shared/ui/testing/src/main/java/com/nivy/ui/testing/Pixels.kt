package com.nivy.ui.testing

import kotlin.math.abs

/** measuringPaparazzi's Pixel 6 Pro: 3.5 px a dp. */
const val PxPerDp = 3.5

/** The sum of the red, green and blue channels' differences of two pixels. */
fun colorDistance(a: Int, b: Int): Int =
    listOf(Red, Green, Blue).sumOf { shift -> abs((a shr shift and Channel) - (b shr shift and Channel)) }

/** The runs of consecutive numbers in this ascending list. */
fun List<Int>.runs(): List<IntRange> {
    val runs = mutableListOf<IntRange>()
    forEach { i ->
        if (runs.lastOrNull()?.last == i - 1) runs[runs.lastIndex] = runs.last().first..i else runs += i..i
    }
    return runs
}

// A pixel's channels: where each sits in its int, and its bits.
private const val Red = 16
private const val Green = 8
private const val Blue = 0
private const val Channel = 0xFF
