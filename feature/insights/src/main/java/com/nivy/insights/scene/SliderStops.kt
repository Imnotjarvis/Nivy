package com.nivy.insights.scene

import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedStops
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Works out where the sliders of a turn's scenes may stop, [reading] the scenes with them at each place. A slider
 * goes only as far as everything on the page can still be worked out with it, so that nothing comes to the
 * page or goes from it as it moves.
 */
internal class SliderStops(private val reading: (List<SavedScene>) -> SceneReader) {
    /**
     * The [scenes] with every stop each slider has room for: from 0 to the most it says, or to where it
     * starts when that's further. None for one that starts below 0, or has no room.
     */
    fun every(scenes: List<SavedScene>): List<SavedScene> {
        val written = reading(scenes).written
        return scenes.mapIndexed { index, scene ->
            val stops = scene.parts.filter { it.sets != null }.mapNotNull { slider ->
                val start = slider.path?.let(scene.data::get)
                val top = written[index].amount(slider.string("most"))
                if (start == null || top == null) null else stops(top.value, start)?.let { SetPath + slider.sets to it }
            }
            // Of two sliders of one amount, the first says how far it goes.
            scene.copy(stops = stops.asReversed().toMap())
        }
    }

    /**
     * The [scenes], each with [every] stop, and with which of its amounts have no slider on the page: its panel is
     * left out, no panel has it, it has no stop, or there's none. Only those [unsure], each scene's by their paths, are
     * looked at. What reads one goes, and may take another slider with it.
     */
    tailrec fun withSliderless(scenes: List<SavedScene>, unsure: List<Set<String>>): List<SavedScene> {
        // Each with its amount, which the words of another scene may have too.
        val onPage = reading(scenes).read().scene.sliders()
            .map { (index, slider) -> slider.path to scenes[index].data[slider.path] }
        val named = scenes.mapIndexed { index, scene ->
            val gone = scene.data.filter { (path, amount) ->
                path.startsWith(SetPath) && path in unsure[index] && path to amount !in onPage
            }
            scene.copy(sliderless = scene.sliderless + gone.keys)
        }
        return if (named == scenes) scenes else withSliderless(named, unsure)
    }

    /**
     * The [scenes], each with [every] stop, with only the stops around where each slider is at which the same is
     * drawn, whatever it comes to. A slider with one stop left is none.
     */
    fun narrowed(scenes: List<SavedScene>): List<SavedScene> {
        val drawn = reading(scenes).read()
        val left = scenes.map { mutableMapOf<String, SavedStops>() }
        // The places to try the next slider with: those before it as far as they go, both ways.
        var places = listOf(scenes)
        drawn.scene.sliders().forEach { (index, slider) ->
            val path = slider.path
            val stops = slider.stops.around(scenes[index].data.getValue(path)) { stop ->
                places.all { reading(it.with(index, path, stop)).read().outline == drawn.outline }
            }
            if (stops != null) {
                left[index][path] = stops
                places = places.flatMap { listOf(it.with(index, path, stops.least), it.with(index, path, stops.most)) }
            }
        }
        return scenes.mapIndexed { index, scene -> scene.copy(stops = left[index].toMap()) }
    }

    private fun Scene.sliders(): List<Pair<Int, ScenePart.Slider>> = panels.filterIsInstance<ScenePanel.OfParts>()
        .flatMap { panel -> panel.parts.filterIsInstance<ScenePart.Slider>().map { panel.scene to it } }
        .distinctBy { (scene, slider) -> scene to slider.path }

    // As many as [MostStops] apart, never past the [top], but to take in where the slider starts.
    private fun stops(top: Double, start: Double): SavedStops? {
        if (start < 0) return null
        val step = Steps.first { maxOf(top, start) / it <= MostStops }
        val most = maxOf(floor(top / step), ceil(start / step)) * step
        return if (most > 0) SavedStops(least = 0.0, most = most, step = step) else null
    }

    // The stops next to each other, on both sides of where a slider [starts], at which it [holds].
    private fun SavedStops.around(starts: Double, holds: (Double) -> Boolean): SavedStops? {
        val (below, above) = all.partition { it <= starts }
        val run = below.asReversed().takeWhile(holds).asReversed() + above.takeWhile(holds)
        return if (run.size > 1) copy(least = run.first(), most = run.last()) else null
    }

    private companion object {
        const val MostStops = 60
        const val Ten = 10
        const val Five = 5

        // How far apart stops are, the least that leaves a slider with no more than [MostStops].
        val Steps = sequenceOf(1.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0) +
            generateSequence(1_000.0) { it * Ten }.flatMap { sequenceOf(it, it * Five) }
    }
}

/** Every stop of a slider, from the least. */
internal val SavedStops.all: List<Double>
    get() = List(((most - least) / step).toInt() + 1) { least + it * step }

private fun List<SavedScene>.with(index: Int, path: String, value: Double): List<SavedScene> =
    mapIndexed { i, scene -> if (i == index) scene.copy(data = scene.data + (path to value)) else scene }
