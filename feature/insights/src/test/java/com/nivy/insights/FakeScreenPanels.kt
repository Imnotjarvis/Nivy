package com.nivy.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.insights.PanelKind
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import kotlinx.serialization.builtins.serializer

/**
 * A screen that lends a panel of each of the [kinds], ready whenever a question is [asked], that shows
 * what [shown] makes of what the answer gives for it, nothing where that's null: a line of words, which
 * goes to [drawn] as the panel is drawn. [working] runs before they're ready, as the screen's own work
 * does.
 */
internal class FakeScreenPanels(
    private vararg val kinds: PanelKind,
    private val working: suspend () -> Unit = {},
    private val shown: (PanelKind, PanelInput) -> String? = { kind, _ -> "The screen's own ${kind.key}" },
) : ScreenPanels {
    /** What its panels were worked out for, a question at a time. */
    val asked = mutableListOf<PanelsAsked>()

    /** What its panels drew, in order. */
    val drawn = mutableListOf<String>()

    override val panels: List<ScreenPanel<String>> =
        kinds.map { kind -> ScreenPanel(kind, String.serializer()) { drawn += it } }

    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        this.asked += asked
        working()
        return panels.map { panel -> panel.readyFor { input -> shown(panel.kind, input) } }
    }
}

/** The panels the [screens] lend, worked out where the test runs. */
internal fun lentBy(vararg screens: ScreenPanels) = LentPanels(screens.toSet(), TestDispatchersProvider)
