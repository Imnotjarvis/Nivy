package com.nivy.insights.scene

import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedSet
import com.nivy.insights.answer.LeftOut
import com.nivy.insights.answer.MaxLines
import com.nivy.insights.answer.Sentence
import com.nivy.insights.answer.leadFirst
import com.nivy.insights.answer.leftOut
import kotlinx.serialization.json.JsonObject

/** Most panels a turn shows, its own and those of earlier answers it changed. */
internal const val MaxScenePanels = 4

/**
 * What a turn's [scenes] show, its own first, then those of earlier answers it changed, of which only the panels
 * that changed: written by the [words], in the [currency], with their sliders where they are, and those [set] as
 * the turn was asked where no scene of its has one.
 */
internal class SceneReader(
    private val scenes: List<SavedScene>,
    private val words: SceneWords,
    private val currency: String,
    private val set: List<SavedSet>,
) {
    private val parts = scenes.map { SceneParts(it.parts) }

    /** What writes each of the scenes. */
    val written: List<SceneWords.Written> = scenes.indices.map(::writer)

    fun read(): Drawn {
        val sentences = parts.firstOrNull()?.sentences.orEmpty().leadFirst()
            .mapNotNull { sentence -> written[0].sentence(sentence)?.let { sentence to it } }
            .take(MaxLines)
        val panels = scenes.indices.flatMap { index -> panelsOf(index) }.take(MaxScenePanels)
        return Drawn(Scene(sentences.map { it.second }, panels), sentences.map { it.first })
    }

    // The panels of the scene at [index] that are whole, in its root's order.
    private fun panelsOf(index: Int): List<ScenePanel> {
        val changed = scenes[index].changed.toSet()
        return parts[index].panels
            .filter { index == 0 || parts[index].within(it).any(changed::contains) }
            .flatMap { ofRoot(it, index) }
            .distinctBy { it.id }
    }

    // What one of the root's parts shows: a panel of Nivy's, one the model put together, or a chart it left out of
    // one, which gets a panel with no title. None for any other part, or one that isn't whole.
    private fun ofRoot(part: JsonObject, index: Int): List<ScenePanel> = try {
        when (part.component) {
            NivyPanelPart -> listOf(nivys(part, index))
            PanelPart -> panel(part, index)
            LinkPart, Root -> emptyList()
            else -> listOfNotNull(untitled(part, index))
        }
    } catch (_: LeftOut) {
        emptyList()
    }

    private fun nivys(part: JsonObject, index: Int): ScenePanel =
        ScenePanel.Nivys(index, part.id, scenes[index].panels[part.id] ?: leftOut())

    // The model's own panel, and one of Nivy's it put in it, which stands under it on its own, as it has its own
    // title: alone where the panel holds nothing else.
    private fun panel(part: JsonObject, index: Int): List<ScenePanel> {
        val held = part.held.map { parts[index][it] ?: leftOut() }
        val nivys = held.filter { it.component == NivyPanelPart }.map { nivys(it, index) }
        val shown = held.filter { it.component != NivyPanelPart && it.component != LinkPart }
        if (shown.size > MaxParts) leftOut()
        val reader = reader(index)
        val words = written[index]
        val read = shown.mapNotNull(reader::read)
        if (read.isEmpty()) return nivys
        val own = ScenePanel.OfParts(
            scene = index,
            id = part.id,
            title = words.words(part.string("title")).orEmpty(),
            legend = words.words(part.string("legend")),
            parts = read,
            finding = words.words(part.string("finding")),
            note = words.words(part.string("note")),
            link = held.filter { it.component == LinkPart }.firstNotNullOfOrNull { link(it, index) },
        )
        return listOf(own) + nivys
    }

    private fun untitled(part: JsonObject, index: Int): ScenePanel? = reader(index).read(part)?.let { read ->
        ScenePanel.OfParts(
            scene = index,
            id = part.id,
            title = "",
            legend = null,
            parts = listOf(read),
            finding = null,
            note = null,
            link = null,
        )
    }

    private fun link(part: JsonObject, index: Int): SceneLink? {
        val opens = scenes[index].links[part.id] ?: return null
        return written[index].words(part.string("label"))?.let { SceneLink(it, opens) }
    }

    private fun reader(index: Int) = PartReader(scenes[index], parts[index], written[index], currency)

    // What writes the scene at [index]: a slider's amount is that scene's own, or another's of the turn, or where
    // the slider was as the turn was asked.
    private fun writer(index: Int): SceneWords.Written = words.with { name ->
        val others = scenes.asSequence().filterIndexed { other, _ -> other != index }
        (sequenceOf(scenes[index]) + others).firstNotNullOfOrNull { it.data[SetPath + name] }
            ?: set.firstOrNull { it.id == name }?.amount
    }
}

/**
 * A turn as it's drawn: its [scene], and of its sentences the ones there are, as the model wrote them
 * ([sentences]), which say which they are wherever its sliders are.
 */
internal class Drawn(val scene: Scene, private val sentences: List<Sentence>) {
    /**
     * What's drawn, but for the numbers in it: the same at two places of a slider when nothing comes to the page or
     * goes from it between them.
     */
    val outline: List<Any?> by lazy { sentences + scene.panels.map { it.outline() } }

    private fun ScenePanel.outline(): List<Any?> = when (this) {
        is ScenePanel.Nivys -> listOf(scene, id)
        is ScenePanel.OfParts ->
            listOf(scene, id, title.isEmpty()) + listOf(legend, finding, note, link).map { it == null } +
                parts.map { it.outline() }
    }

    private fun ScenePart.outline(): List<Any?> = when (this) {
        is ScenePart.Figures -> items.map { it.note == null }
        is ScenePart.Choice -> options.map { it.part.outline() }
        is ScenePart.Slider -> listOf(path)
        is ScenePart.Flow, is ScenePart.Bridge, is ScenePart.Course, is ScenePart.Hundred, is ScenePart.Compare ->
            emptyList()
    }
}

// The most parts a panel of the model's shows, a slider among them.
private const val MaxParts = 3
