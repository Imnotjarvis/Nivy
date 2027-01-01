package com.nivy.insights.scene

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedScene
import com.nivy.data.insights.SavedTotals
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.LentPanels
import com.nivy.insights.answer.PanelSlots
import com.nivy.insights.answer.SentTotals
import com.nivy.insights.answer.readPanel
import com.nivy.wallet.ui.insights.ReadyPanel
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest
import java.util.Locale

/**
 * Reads the reply to one question of a chat as the model writes it ([replyIn]): each sentence that passes and
 * each panel once it's whole, with every number written by the phone, the panels a screen lends as they are now,
 * and the panels of earlier answers it changes, each a copy, as the earlier answer stays as it was.
 *
 * @property asked the turn with nothing in it yet: the question, and what went with it.
 * @property before the chat's turns before it, the oldest first.
 * @property sent the totals that were sent, which every figure is worked out from.
 * @property offered the kinds of Nivy's own panels the model was offered.
 * @property ready of the kinds the [lent] panels are of, those with something to show.
 */
internal class SceneReading(
    private val asked: SavedTurn,
    private val before: List<SavedTurn>,
    private val sent: InsightsPayload,
    private val offered: Set<PanelKind>,
    private val lent: LentPanels,
    private val ready: Map<PanelKind, ReadyPanel>,
) {
    /**
     * What a reply comes to so far.
     *
     * @property turn the turn as the page can show it; null until a sentence of it passes.
     * @property wrote whether there's a sentence in it at all, one that passes or not.
     * @property whole whether every part it names has come, and it doesn't end within one: that it's all there,
     * also where the connection broke before the model said so.
     */
    data class Read(val turn: SavedTurn?, val wrote: Boolean, val whole: Boolean)

    private val totals = SentTotals(sent)
    private val typed = (before + asked).typedNumbers(sent.currency)
    private val kept = SavedTotals(
        id = sent.totalsId(),
        grouping = sent.grouping.key,
        currency = sent.currency,
        today = sent.today,
        monthStartDay = sent.monthStartDay,
        names = totals.numberedNames,
    )

    // The earlier answers it can change, by the surface each had in the request.
    private val surfaces = surfacesOf(before, kept.id)

    // A panel of Nivy's own is kept as it's read, so it can't hold what a slider is set to.
    private val slots = PanelSlots(sent, typed, IdsOf(totals) { null })

    // What each panel the model asked for came to, null for nothing: worked out once, as the reply is read
    // again each time there's more of it.
    private val filled = mutableMapOf<SavedPanel, SavedPanel?>()

    // What was read last, over or not, and what it came to: most of what comes ends no part, and changes nothing.
    private var last: Pair<Pair<Reply, Boolean>, Read>? = null

    /**
     * What the [reply] comes to, as far as it's written, or all of it with [over]: only then does it show the
     * panels of earlier answers it changes, as until then there may be more of a change to come.
     */
    suspend fun read(reply: String, over: Boolean): Read {
        val written = replyIn(reply)
        val inIt = written.copy(cut = false) to over
        val read = last?.takeIf { it.first == inIt }?.second ?: read(inIt.first, over).also { last = inIt to it }
        return read.copy(whole = read.whole && !written.cut)
    }

    private suspend fun read(reply: Reply, over: Boolean): Read {
        val own = reply.own(surfaces.keys)
        val start = reply.dataOf(own, own)
        val answer = SavedScene(asked.askedAt, reply.partsOf(own, own).values.toList(), start = start)
        val anew = mutableMapOf<String, Double>()
        val changed = surfaces.filterKeys { it != own }.mapNotNull { (surface, turn) ->
            // A slider the last change to it left out may be on the page again.
            before.sceneNow(turn.askedAt)?.copy(sliderless = emptySet())?.let { scene ->
                val data = scene.anewIn(reply.dataOf(surface, own)).also(anew::putAll)
                scene.changedBy(reply.partsOf(surface, own), data)
            }
        }
        val parts = SceneParts(answer.parts)
        val turn = if (over) turnOf(answer, changed, anew) else turnOf(answer, emptyList(), emptyMap())
        return Read(turn, wrote = parts.sentences.isNotEmpty(), whole = parts.whole && changed.all { it.changeCame() })
    }

    // The turn with its own scene, the [answer], and the earlier ones it [changed], whose data it set [anew]; null
    // until a sentence passes, and when none is left without the ones that have nothing on the page.
    private suspend fun turnOf(answer: SavedScene, changed: List<SavedScene>, anew: Map<String, Double>): SavedTurn? {
        val used = NotedTotals(totals)
        val words = SceneWords(used, typed, advice = asked.question != null)
        fun reading(scenes: List<SavedScene>) = SceneReader(scenes, words, asked.set)
        val all = listOf(answer) + changed
        if (reading(all).read().scene.sentences.isEmpty()) return null

        val stops = SliderStops(::reading)
        // The amounts that may have no slider on the page: all the answer's own, and an earlier one's set anew or with
        // none so far. Any other had one, and stands where that was.
        val unsure = listOf(answer.data.keys) +
            changed.map { anew.keys + before.sceneNow(it.answers)?.sliderless.orEmpty() }
        val complete = stops.withSliderless(stops.every(withPanels(all)), unsure)
        // An earlier answer's with nothing on the page of what was changed isn't one it changed.
        val drawn = reading(complete).read().scene.panels.mapTo(mutableSetOf(0)) { it.scene }
        val shown = complete.filterIndexed { index, _ -> index in drawn }.withAmountsOf(anew)
        val scenes = stops.narrowed(shown.sharingSliders())
        val left = reading(scenes).read().scene.sentences
        val figures = used.figures.toMap()
        return if (left.isEmpty()) null else asked.copy(totals = kept.copy(figures = figures), scenes = scenes)
    }

    // The [scenes] with what their links open, and Nivy's own panels in them: those the reply writes read and
    // filled, the others as they were. The same one twice adds nothing, nor does a second finding alone.
    private suspend fun withPanels(scenes: List<SavedScene>): List<SavedScene> {
        val seen = mutableSetOf<Any>()
        return scenes.mapIndexed { index, scene ->
            val parts = SceneParts(scene.parts)
            val panels = mutableMapOf<String, SavedPanel>()
            parts.panels.flatMap { parts.within(it) }.distinct().mapNotNull { parts[it] }
                .filter { it.component == NivyPanelPart }
                .forEach { part ->
                    val asItWas = index > 0 && part.id !in scene.changed
                    val panel = if (asItWas) scene.panels[part.id] else nivys(part)
                    if (panel != null && seen.add(panel.shows(index))) panels[part.id] = panel
                }
            val links = scene.parts.filter { it.component == LinkPart }
                .mapNotNull { link -> sent.opened(link, asked.period)?.let { link.id to it } }
            scene.copy(panels = panels, links = links.toMap())
        }
    }

    // One of Nivy's own panels, as the answer keeps it, one a screen lends with what it shows as of now.
    private suspend fun nivys(part: JsonObject): SavedPanel? {
        val panel = (part["panel"] as? JsonObject)?.let { readPanel(it, sent, slots, offered) } ?: return null
        if (panel !in filled) filled[panel] = lent.filled(panel, ready)
        return filled[panel]
    }
}

/** What says which totals these are: the same for two questions sent the same, a SHA-256 of what's sent. */
internal fun InsightsPayload.totalsId(): String = MessageDigest.getInstance("SHA-256")
    .digest(toJson().toByteArray())
    .joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }

// What tells a panel from another of its turn: what a screen's shows, that it's a finding alone, of which a scene,
// by its place, [scene], has one, or all there is in it.
private fun SavedPanel.shows(scene: Int): Any = when {
    data != null -> kind to data
    kind == PanelKind.Finding.key -> kind to scene
    else -> this
}

// Of the [data] a reply writes for this scene, an earlier answer's as it is now, what's new to it, or set to another
// value than it started at. Whatever else the person set stays as they have it.
private fun SavedScene.anewIn(data: Map<String, Double>): Map<String, Double> =
    data.filter { (path, value) -> start[path] != value }

// This scene, an earlier answer's as it is now, with the [parts] a reply writes for it, and its data set [anew]. Null
// when that changes nothing.
private fun SavedScene.changedBy(parts: Map<String, JsonObject>, anew: Map<String, Double>): SavedScene? {
    val all = this.parts.associateBy { it.id } + parts
    val changed = all.values.map { it.id to (it.component in SetByThePerson && it.path in anew) }
        .filter { (id, setAnew) -> setAnew || id in parts }.map { (id, _) -> id }
    if (changed.isEmpty()) return null
    return copy(parts = all.values.toList(), changed = changed, start = start + anew, data = this.data + anew)
}

// These scenes of a turn, the answer's own first, which also gets each amount the turn set [anew] in an earlier answer
// that isn't among them: its name then stands for that, or for nothing where it doesn't count, and never for where the
// slider was before.
private fun List<SavedScene>.withAmountsOf(anew: Map<String, Double>): List<SavedScene> {
    val left = anew.filterKeys { path -> path.startsWith(SetPath) && none { path in it.data } }
    return listOf(first().run { copy(data = data + left) }) + drop(1)
}

// Whether every part the ones changed hold has come.
private fun SavedScene.changeCame(): Boolean {
    val parts = SceneParts(parts)
    return changed.all { id -> parts[id]?.held.orEmpty().all { parts[it] != null } }
}

// These scenes, the answer's own first, with each amount the answer has that a slider of the others is at read from
// that slider: models write it in both, and the answer's words follow the slider the page has.
private fun List<SavedScene>.sharingSliders(): List<SavedScene> {
    val answer = first()
    val others = drop(1)
    val own = answer.parts.mapNotNull { it.sets }
    val shared = answer.start.filter { (path, amount) ->
        val name = path.removePrefix(SetPath)
        name !in own && others.any { scene -> scene.data[path] == amount && scene.parts.any { it.sets == name } }
    }
    return listOf(answer.copy(start = answer.start - shared.keys, data = answer.data - shared.keys)) + others
}

private val SetByThePerson = setOf(SliderPart, ChoicePart)
