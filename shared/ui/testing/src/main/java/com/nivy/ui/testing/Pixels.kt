package com.nivy.ui.testing

import kotlin.math.abs
import kotlin.math.sqrt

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

/** The side, in px, of a square with the area of the points' convex hull. */
fun outlineSide(points: List<Pair<Int, Int>>): Double = sqrt(area(hull(points)))

// Andrew's monotone chain: the outline around the points, counterclockwise.
private fun hull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val sorted = points.distinct().sortedWith(compareBy({ it.first }, { it.second }))
    fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>) =
        (a.first - o.first).toLong() * (b.second - o.second) - (a.second - o.second).toLong() * (b.first - o.first)
    fun half(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val chain = mutableListOf<Pair<Int, Int>>()
        points.forEach { p ->
            while (chain.size >= 2 && cross(chain[chain.size - 2], chain.last(), p) <= 0) {
                chain.removeAt(chain.lastIndex)
            }
            chain += p
        }
        return chain.dropLast(1)
    }
    return half(sorted) + half(sorted.reversed())
}

// The shoelace formula.
private fun area(polygon: List<Pair<Int, Int>>): Double = abs(
    polygon.indices.sumOf { i ->
        val (x1, y1) = polygon[i]
        val (x2, y2) = polygon[(i + 1) % polygon.size]
        x1.toLong() * y2 - x2.toLong() * y1
    }
) / 2.0

// A pixel's channels: where each sits in its int, and its bits.
private const val Red = 16
private const val Green = 8
private const val Blue = 0
private const val Channel = 0xFF
