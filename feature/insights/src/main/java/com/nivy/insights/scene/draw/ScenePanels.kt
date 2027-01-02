package com.nivy.insights.scene.draw

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.SavedLink
import com.nivy.insights.AnswerPanel
import com.nivy.insights.LentPanels
import com.nivy.insights.SplitStop
import com.nivy.insights.scene.Scene
import com.nivy.insights.scene.ScenePanel
import com.nivy.insights.scene.ScenePart
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.FlowChart
import com.nivy.wallet.ui.component.FlowStream
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote

/**
 * The panels of a [scene], as it's shown ([asShown]), each 16 dp under what's above it: Nivy's own as
 * [AnswerPanel] draws them, those a screen lends by the [lent], and the model's part by part, in the app's own
 * look. What's written here is in the [currency].
 *
 * They hold nothing of the answer: a slider moved to another stop, or another view chosen, hands [onSet] the place
 * of its scene among its turn's, its path in the scene's data and what it's set to, and what follows it shows once
 * that comes back in the scene. A salary split's slider sets nothing of it: [splitStopOf] a panel, by its scene and
 * its id, is where that one is. A link's tap hands [onOpen] what it opens. Each panel is drawn inside [around],
 * with which the page brings it in.
 */
@Composable
internal fun ScenePanels(
    scene: Scene,
    currency: String,
    lent: LentPanels,
    splitStopOf: (scene: Int, panel: String) -> SplitStop,
    onSet: (scene: Int, path: String, value: Double) -> Unit,
    onOpen: (SavedLink) -> Unit,
    around: @Composable (panel: @Composable () -> Unit) -> Unit = { it() },
) {
    scene.panels.forEach { panel ->
        key(panel.scene, panel.id) {
            when (panel) {
                is ScenePanel.Nivys ->
                    AnswerPanel(panel.panel, currency, lent, splitStopOf(panel.scene, panel.id), around)
                is ScenePanel.OfParts -> {
                    Spacer(Modifier.height(16.dp))
                    around {
                        PartsPanel(panel, currency, onSet = { path, value -> onSet(panel.scene, path, value) }, onOpen)
                    }
                }
            }
        }
    }
}

// The model's panel: its parts one under the other, then its finding, its note, and its link at the foot.
@Composable
private fun PartsPanel(
    panel: ScenePanel.OfParts,
    currency: String,
    onSet: (path: String, value: Double) -> Unit,
    onOpen: (SavedLink) -> Unit,
) {
    ChartPanel(title = panel.title, legend = { panel.legend?.let { LegendText(it) } }) {
        panel.parts.forEachIndexed { index, part ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            Part(part, currency, onSet)
        }
        panel.finding?.let {
            Spacer(Modifier.height(16.dp))
            PanelNote(it)
        }
        panel.note?.let {
            Spacer(Modifier.height(if (panel.finding != null) 4.dp else 16.dp))
            ContextNote(it)
        }
        panel.link?.let { link -> PanelLink(link.label) { onOpen(link.opens) } }
    }
}

/** What a panel shows, a chart, figures or a control, the full width of the panel: rows and words 8 dp in. */
@Composable
internal fun Part(part: ScenePart, currency: String, onSet: (path: String, value: Double) -> Unit) {
    when (part) {
        is ScenePart.Figures -> FiguresPart(part, currency)
        is ScenePart.Flow -> FlowChart(part.whole.drawn(), currency)
        is ScenePart.Bridge -> BridgeChart(part, currency)
        is ScenePart.Course -> CourseChart(part, currency)
        is ScenePart.Hundred -> HundredChart(part, currency)
        is ScenePart.Compare -> CompareRows(part, currency)
        is ScenePart.Slider -> AmountSlider(part, onSet)
        is ScenePart.Choice -> ViewChoice(part, currency, onSet)
    }
}

private fun ScenePart.Flow.Stream.drawn(): FlowStream =
    FlowStream(label, value.value, tone, parts.map { it.drawn() }, income)

// Opens the app's own page on what the panel shows: underlined, as it's no button's shape that says so.
@Composable
private fun PanelLink(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = rowStyle().copy(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline),
        )
    }
}
