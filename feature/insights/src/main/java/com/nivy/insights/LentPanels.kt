package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedPanel
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.YearMonth
import javax.inject.Inject

/**
 * The panels the app's screens lend Insights ([ScreenPanels]), those of the kinds Nivy fills: which
 * have something to show for a question, what an answer keeps of each, and how a kept one is drawn.
 */
@Stable
class LentPanels @Inject constructor(
    private val screens: Set<@JvmSuppressWildcards ScreenPanels>,
    private val dispatchers: DispatchersProvider,
) {
    private val panels: Map<PanelKind, ScreenPanel<*>> = screens.flatMap { it.panels }.associateBy { it.kind }

    /**
     * Those with something to show in a question's answer, as [asked], by kind, in the catalog's
     * order. The screens work theirs out all at once, off the main thread; one that fails has none.
     */
    suspend fun ready(asked: PanelsAsked): Map<PanelKind, ReadyPanel> = withContext(dispatchers.default) {
        val ready = screens.map { screen -> async { orNull { screen.ready(asked) }.orEmpty() } }.awaitAll().flatten()
        ready.sortedBy { it.kind }.associateBy { it.kind }
    }

    /**
     * A [panel] of an answer with all it shows: one of a kind Nivy fills with what its [ready] panel
     * works out for the month and the amounts it holds, off the main thread, or null where that comes
     * to nothing, or fails; one of the model's kinds as it is.
     */
    suspend fun filled(panel: SavedPanel, ready: Map<PanelKind, ReadyPanel>): SavedPanel? {
        val kind = PanelKind.of(panel.kind)
        if (kind?.filledBy != PanelFiller.Nivy) return panel
        val input = PanelInput(
            month = panel.month?.let(YearMonth::parse),
            change = panel.change?.value,
            against = panel.against?.value,
        )
        val data = withContext(dispatchers.default) { orNull { ready[kind]?.data?.invoke(input) } }
        return data?.let { panel.copy(data = it) }
    }

    /**
     * What draws a kept [panel] of a kind a screen lends; null for a kind none lends, a panel without
     * data, or one whose data doesn't read, as another version's may not.
     */
    fun drawing(panel: SavedPanel): (@Composable () -> Unit)? =
        panel.data?.let { kept -> panels[PanelKind.of(panel.kind)]?.drawing(kept) }

    // What a screen's [work] comes to, null where it fails. Whatever goes wrong in one screen only
    // leaves its panels out: the answer, paid for by then, is worth showing without them.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T : Any> orNull(work: suspend () -> T?): T? = try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "A screen couldn't work out its panels for an answer")
        null
    }
}
