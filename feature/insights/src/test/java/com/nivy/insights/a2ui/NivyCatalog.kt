package com.nivy.insights.a2ui

import kotlinx.serialization.json.JsonPrimitive
import com.nivy.data.insights.PanelSlot
import com.nivy.data.insights.PanelKind
import androidx.a2ui.compose.runtime.A2uiComponentModel
import androidx.a2ui.compose.runtime.A2uiComponentProperties
import androidx.a2ui.compose.runtime.A2uiComponentScope
import androidx.a2ui.compose.runtime.A2uiComponentState
import androidx.a2ui.compose.runtime.A2uiProperty
import androidx.a2ui.compose.runtime.observeA2uiComponentState
import androidx.a2ui.compose.ui.A2uiCatalog
import androidx.a2ui.compose.ui.A2uiComponent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.SavedMeasure
import com.nivy.insights.AnswerPanels
import com.nivy.insights.LentPanels
import com.nivy.insights.Sentence
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.readPanels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The parts a scene is made of: what the model may ask for, by name, and nothing else. */
internal val NivyCatalog: A2uiCatalog by lazy {
    A2uiCatalog(
        catalogId = "nivy/insights/1",
        components = listOf(
            AnswerPart,
            SentencePart,
            PanelPart,
            FigurePart,
            FlowPart,
            BridgePart,
            CoursePart,
            HundredPart,
            ComparePart,
            SliderPart,
            ChoicePart,
            LinkPart,
            NivyPanelPart,
        ),
    )
}

/** What a screen of the app lends the scene's own panels, as an answer of today's is lent them. */
internal val LocalLent = staticCompositionLocalOf<LentPanels> { error("Outside a scene") }

/** How far each child of the answer has come in, by its place, from 0 to 1. */
internal val LocalComing = staticCompositionLocalOf<(Int) -> Float> { { 1f } }

/** Whether only a scene's panels are drawn, as where a later answer changed one of an earlier answer's. */
internal val LocalPanelsOnly = staticCompositionLocalOf { false }

/** Whether this part, one of the [NivyCatalog]'s, [holds][Part.holds]. */
private fun A2uiComponentModel.holds(scene: SceneWords): Boolean =
    (NivyCatalog.components.firstOrNull { it.name == type } as? Part)?.holds(properties, scene) ?: true

/** What a part of the catalog is: its name, what it says to the model, and its properties. */
internal abstract class Part(
    override val name: String,
    override val description: String,
    override val properties: List<A2uiProperty<*>>,
) : A2uiComponent {
    /**
     * Whether the phone can work out all that this part shows. One it can't isn't drawn, nor is the panel around
     * it, as a line of the answer is left out: never with a value missing, or taken for zero.
     */
    open fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean = true

    @Composable
    override fun A2uiComponentScope.Content(properties: A2uiComponentProperties, modifier: Modifier) =
        Drawn(properties, modifier)

    @Composable
    protected abstract fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier)
}

private object AnswerProps {
    val children = A2uiProperty.childList("children", required = true, description = "Sentences first, then panels")
}

private object AnswerPart : Part(
    name = "Answer",
    description = "The answer, always the root: 1 to 4 Sentences, then 1 or 2 Panels or NivyPanels.",
    properties = listOf(AnswerProps.children),
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val coming = LocalComing.current
        val panelsOnly = LocalPanelsOnly.current
        val scene = LocalSceneWords.current
        Column(modifier) {
            properties.bindChildReferences(AnswerProps.children).orEmpty().forEachIndexed { index, child ->
                val state = observeA2uiComponentState(child) as? A2uiComponentState.Success ?: return@forEachIndexed
                // A sentence with a number the phone can't write leaves no room behind it.
                if (state.component.type == "Sentence" && (panelsOnly || !state.component.holds(scene))) return@forEachIndexed
                val come = coming(index)
                if (come <= 0f) return@forEachIndexed
                Column(Modifier.alpha(come).padding(top = ((1f - come) * RiseFrom).dp)) {
                    val gap = when (state.component.type) {
                        "Sentence" -> if (index == 0) 0.dp else 12.dp
                        // Today's panels bring the room over them.
                        "NivyPanel", "Panel" -> 0.dp
                        else -> 16.dp
                    }
                    Spacer(Modifier.height(gap))
                    if (state.component.type in OnThePage) {
                        A2uiComponent(state.component)
                    } else if (state.component.holds(scene)) {
                        // A chart the model left out of a panel gets one, with no title.
                        ChartPanel(title = "", legend = {}) { A2uiComponent(state.component) }
                    }
                }
            }
        }
    }

    private val OnThePage = setOf("Sentence", "Panel", "NivyPanel")
    private const val RiseFrom = 12f
}

private object SentenceProps {
    val text = A2uiProperty.string("text", required = true, description = "One sentence, its numbers as placeholders")
    val role = A2uiProperty.stringEnum("role", listOf("answer", "reason", "missing"), required = true)
}

private object SentencePart : Part(
    name = "Sentence",
    description = "A sentence of the answer, on the page itself.",
    properties = listOf(SentenceProps.text, SentenceProps.role),
) {
    override fun holds(properties: A2uiComponentProperties, scene: SceneWords): Boolean =
        scene.words(properties[SentenceProps.text]) != null

    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val text = LocalSceneWords.current.words(properties[SentenceProps.text]) ?: return
        Sentence(text, isAnswer = properties[SentenceProps.role] == "answer", readAsItComes = false)
    }
}

private object PanelProps {
    val title = A2uiProperty.string("title", required = true, description = "What it shows, in 2 to 5 words")
    val legend = A2uiProperty.string("legend", description = "A few grey words beside the title, as the whole's amount")
    val children = A2uiProperty.childList("children", required = true, description = "1 to 3 parts, one of them a chart")
    val finding = A2uiProperty.string("finding", description = "What the chart shows, in one sentence")
    val note = A2uiProperty.string("note", description = "One more fact, in grey")
}

private object PanelPart : Part(
    name = "Panel",
    description = "A panel: a title, the parts in it one under the other, then its finding.",
    properties = with(PanelProps) { listOf(title, legend, children, finding, note) },
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        val legend = scene.words(properties[PanelProps.legend])
        val parts = properties.bindChildReferences(PanelProps.children).orEmpty()
            .mapNotNull { (observeA2uiComponentState(it) as? A2uiComponentState.Success)?.component }
        if (parts.any { !it.holds(scene) }) return
        Spacer(Modifier.height(16.dp))
        ChartPanel(
            title = scene.words(properties[PanelProps.title]).orEmpty(),
            legend = { if (legend != null) LegendText(legend) },
        ) {
            val children = properties.bindChildReferences(PanelProps.children).orEmpty().map { it.id }
            val links = children.filter { (observeA2uiComponentState(it) as? A2uiComponentState.Success)?.component?.type == "Link" }
            Children(children - links.toSet())
            val finding = scene.words(properties[PanelProps.finding])
            if (finding != null) {
                Spacer(Modifier.height(16.dp))
                PanelNote(finding)
            }
            scene.words(properties[PanelProps.note])?.let {
                Spacer(Modifier.height(if (finding != null) 4.dp else 16.dp))
                ContextNote(it)
            }
            // What opens the app's own screen goes last, wherever the model put it.
            Children(links)
        }
    }
}

// The parts of a panel, 16 dp apart; one that hasn't come yet, or didn't pass, leaves no room.
@Composable
private fun A2uiComponentScope.Children(ids: List<String>) {
    var first = true
    ids.forEach { id ->
        val state = observeA2uiComponentState(id) as? A2uiComponentState.Success ?: return@forEach
        if (!first) Spacer(Modifier.height(16.dp))
        first = false
        A2uiComponent(state.component)
    }
}

private object ChoiceProps {
    val label = A2uiProperty.string("label", required = true, description = "1 or 2 words")
    val child = A2uiProperty.componentId("child", required = true)
    val options = A2uiProperty.nestedObjectList(
        "options",
        listOf(label, child),
        required = true,
        minItems = 2,
        maxItems = 3,
        isAdditionalPropertiesAllowed = false,
    )
    val value = A2uiProperty.dynamicNumber("value", required = true, description = "The one shown, bound to /view/NAME")
}

private object ChoicePart : Part(
    name = "Choice",
    description = "2 or 3 views of the same figures in one panel, one shown at a time: the person taps to change.",
    properties = listOf(ChoiceProps.options, ChoiceProps.value),
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        val options = properties[ChoiceProps.options].orEmpty()
        val shown = (properties.bind(ChoiceProps.value)?.toInt() ?: 0).coerceIn(options.indices)
        val show = properties.bindUpdater(ChoiceProps.value)
        Column(modifier) {
            // On a panel the track takes the page's color.
            MaterialTheme(MaterialTheme.colorScheme.copy(surfaceVariant = MaterialTheme.colorScheme.surface)) {
                SegmentedTrack(
                    labels = options.map { scene.words(it[ChoiceProps.label]).orEmpty() },
                    selected = shown,
                ) { show?.invoke(it) }
            }
            Spacer(Modifier.height(16.dp))
            options.getOrNull(shown)?.get(ChoiceProps.child)?.let { Children(listOf(it)) }
        }
    }
}

private object LinkProps {
    val label = A2uiProperty.string("label", required = true, description = "What opens, in 2 to 4 words")
    val opens = A2uiProperty.action(
        "opens",
        required = true,
        description = "The app's screen, an event named open, its context {screen: category|month|budgets|trends, id, month}",
    )
}

private object LinkPart : Part(
    name = "Link",
    description = "Opens the app's own screen on what the panel shows, one a panel at most.",
    properties = listOf(LinkProps.label, LinkProps.opens),
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val label = LocalSceneWords.current.words(properties[LinkProps.label]) ?: return
        val opens = properties[LinkProps.opens]
        Box(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) { opens?.let(::dispatchAction) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                ),
            )
        }
    }
}

private object NivyPanelProps {
    val panel = A2uiProperty.any("panel", required = true, description = "One panel, as the panels' rules have it")
}

private object NivyPanelPart : Part(
    name = "NivyPanel",
    description = "One of the panels Nivy already draws, whole: its title, chart and finding. For what happened over the months, and the budgets.",
    properties = listOf(NivyPanelProps.panel),
) {
    @Composable
    override fun A2uiComponentScope.Drawn(properties: A2uiComponentProperties, modifier: Modifier) {
        val scene = LocalSceneWords.current
        val panel = (properties[NivyPanelProps.panel].asJson() as? JsonObject)?.let(::used) ?: return
        val json = JsonObject(mapOf("panels" to JsonArray(listOf(panel))))
        val panels = readPanels(json, scene.payload, scene.questions.joinToString("\n"), offeredKinds(scene.payload))
        AnswerPanels(panels, scene.currency, LocalLent.current)
    }
}

// The fields of [panel] its kind uses. Models fill others too, and today's rules leave the whole panel out for one.
private fun used(panel: JsonObject): JsonObject {
    val kind = PanelKind.of((panel["kind"] as? JsonPrimitive)?.content.orEmpty()) ?: return panel
    val slots = PanelSlot.entries.filter { it !in kind.slots }.map { it.name.lowercase() }
    return JsonObject(panel - slots.toSet())
}

/** Whether a value is money, and so written in green or red where it says which way it went. */
internal val com.nivy.data.insights.SavedValue.isAmount: Boolean get() = measure == SavedMeasure.Amount
