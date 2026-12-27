package com.nivy.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorStrength
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedLink
import com.nivy.data.insights.SavedTurn
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.thenIf
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.insights.scene.Scene
import com.nivy.insights.scene.draw.GivenAmounts
import com.nivy.insights.scene.draw.ScenePanels
import com.nivy.insights.scene.draw.asShown
import com.nivy.insights.scene.draw.givenBy
import com.nivy.insights.scene.sceneOf
import com.nivy.ui.R
import com.nivy.wallet.utils.AppNumberFormat
import kotlinx.coroutines.flow.first
import java.time.Instant
import kotlin.math.ceil

// What was asked in Insights and what came of it, as a chat: each question in a bubble at the end, its
// answer on the page under it.

/** How far the page fades out as it goes under the header, and over the question's box. */
private val FadeHeight = 24.dp

/**
 * The chat, each question with its answer: those [before] the last one, then what the page [shows] of that,
 * which with nothing asked is the greeting, one of whose questions is on the salary's split if it [hasSplit]. The
 * last one takes all the room there is, or more, so that a question sent from this page ([sentHere]) comes to its
 * top, those before it scrolled away, and the answer is written in the room under it. A chat the page opens with, or
 * gets back, is there from its first frame, unless [scroll] says where the page was left. The oldest turns, so many
 * as are [earlier], are left off the page until it's scrolled to its top: those that brings come over what's read,
 * which stays where it is. [onEvent] hears of that, of a question tapped in the greeting and of what's set in an
 * answer, but for the salary splits' sliders, whose stops are in [splitStops]. A link's tap goes to [onOpen].
 */
@Composable
internal fun Conversation(
    before: List<SavedTurn>,
    earlier: Int,
    shows: InsightsShows,
    sentHere: Boolean,
    hasSplit: Boolean,
    lent: LentPanels,
    splitStops: SplitStops,
    onEvent: (InsightsEvent) -> Unit,
    onOpen: (SavedLink) -> Unit,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
) {
    val greets = shows == InsightsShows.NothingAsked
    val greeting = rememberScrollState()
    val last = shows as? InsightsShows.Answer
    val place = remember(scroll) { LastPlace(scroll) }
    SideEffect { if (greets) place.toShow = true }
    LaunchedEffect(last?.turn?.askedAt) {
        if (sentHere && last != null) {
            // Once it's laid out under those before it.
            withFrameNanos {}
            scroll.animateScrollTo(place.top, appearTween())
        }
    }
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(scroll, earlier) {
        if (earlier > 0) {
            // Once those that came last are laid out, which takes the page off its top.
            withFrameNanos {}
            snapshotFlow { scroll.value }.first { it == 0 }
            currentOnEvent(InsightsEvent.ShowEarlier)
        }
    }
    BoxWithConstraints(
        modifier.fadedEnds(if (greets) greeting else scroll, MaterialTheme.colorScheme.background),
    ) {
        val whole = Modifier.heightIn(min = maxHeight)
        if (greets) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(greeting),
            ) {
                Greeting(hasSplit, onSuggestion = { onEvent(InsightsEvent.ChangeQuestion(it)) }, whole)
            }
        } else if (shows != InsightsShows.Opening) {
            Column(
                Modifier
                    .fillMaxSize()
                    .keepsPlace(place, earlier)
                    .nestedScroll(rememberHeldTop(earlier > 0))
                    .verticalScroll(scroll),
            ) {
                // One list, so that an answer stays as it is once another question follows it.
                val turns = before + listOfNotNull(last?.turn)
                for (i in earlier..turns.lastIndex) {
                    val turn = turns[i]
                    val isLast = last != null && i == turns.lastIndex
                    key(turn.askedAt) {
                        Exchange(
                            modifier = if (isLast) Modifier.last(place).then(whole) else Modifier,
                            shown = rememberShown(turn, turns.take(i)),
                            progress = if (isLast) last.progress else AnswerProgress.Whole,
                            isFirst = i == 0,
                            isLast = isLast,
                            sentHere = sentHere,
                            lent = lent,
                            splitStops = splitStops,
                            onSet = onEvent,
                            onOpen = onOpen,
                        )
                    }
                }
                if (shows is InsightsShows.Failed) {
                    Failure(shows.failure, isFirst = before.isEmpty(), Modifier.last(place).then(whole))
                }
            }
        }
    }
}

/**
 * A [turn] as it's drawn: its [scene], and what the person has [given] by it, whose amounts the page hides with
 * its own.
 */
@Immutable
private class ShownTurn(val turn: SavedTurn, val scene: Scene, val given: GivenAmounts)

// What the page shows of a [turn] that comes after those [before] it: worked out again only as it changes itself,
// as when one of its sliders moves, since of those before it only what was asked counts, and what went with that;
// and as another number format is chosen, which its numbers are written in.
@Composable
private fun rememberShown(turn: SavedTurn, before: List<SavedTurn>): ShownTurn {
    val asked = before.map { it.question to it.set }
    return remember(turn, asked, AppNumberFormat.chosen) {
        val chat = before + turn
        ShownTurn(turn, sceneOf(turn, chat), givenBy(turn, chat))
    }
}

/**
 * Where the last question of a chat, with its answer, is in the page that's scrolled by [scroll], as it's laid
 * out: its [top], and whether that's still [to be shown][toShow], as a chat the page didn't see asked comes.
 */
private class LastPlace(private val scroll: ScrollState) {
    var toShow = scroll.value == AtLastQuestion
    var height = 0
    var top = 0
        private set

    // How many turns weren't on the page as it was last laid out.
    private var earlier = 0

    // The chat laid out in a [page] so tall, but for the [earlier] turns: the last question is what's at its
    // foot. Before it's drawn, it's scrolled there, or by as much as turns that weren't there came over it.
    fun laidOut(page: Int, earlier: Int) = Snapshot.withoutReadObservation {
        val was = top
        top = scroll.maxValue + page - height
        when {
            toShow -> scroll.dispatchRawDelta((top - scroll.value).toFloat())
            earlier < this.earlier -> scroll.dispatchRawDelta((top - was).toFloat())
        }
        toShow = false
        this.earlier = earlier
    }
}

/** Where a page that opens at its last question is scrolled, until it's laid out and there's a place for it. */
internal const val AtLastQuestion = Int.MAX_VALUE

// The last question with its answer.
private fun Modifier.last(place: LastPlace): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    place.height = placed.height
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

// The page the chat is scrolled in, around what scrolls it, which knows by then how far that can go.
private fun Modifier.keepsPlace(place: LastPlace, earlier: Int): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    place.laidOut(placed.height, earlier)
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

// What's left over of a drag down at the chat's top, while turns are [leftOff] the page: the drag brings those, so
// it's taken here, or the page would start down with the finger to go back, and hang there as they come in. With
// none left off, it goes back as on any page.
@Composable
private fun rememberHeldTop(leftOff: Boolean): NestedScrollConnection {
    val holds by rememberUpdatedState(leftOff)
    return remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (holds && source == NestedScrollSource.UserInput && available.y > 0f) {
                    Offset(0f, available.y)
                } else {
                    Offset.Zero
                }
        }
    }
}

// The page fades out into its color, [page], under the header once it's scrolled, and over the question's
// box while there's more under it.
private fun Modifier.fadedEnds(scroll: ScrollState, page: Color): Modifier = drawWithCache {
    // Shorter where the keyboard and larger text leave the page next to no room.
    val height = minOf(FadeHeight.toPx(), size.height / 2)
    val area = Size(size.width, height)
    val foot = size.height - height
    val clear = page.copy(alpha = 0f)
    val atTop = Brush.verticalGradient(listOf(page, clear), startY = 0f, endY = height)
    val atFoot = Brush.verticalGradient(listOf(clear, page), startY = foot, endY = size.height)
    onDrawWithContent {
        drawContent()
        if (scroll.canScrollBackward) drawRect(atTop, size = area)
        if (scroll.canScrollForward) drawRect(atFoot, topLeft = Offset(0f, foot), size = area)
    }
}

// Nothing asked yet: Nivy's mark, what the page is for, and questions to start from, each a tap that puts
// it in the box, not one that sends it.
@Composable
private fun Greeting(hasSplit: Boolean, onSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    val suggestions = listOf(
        stringResource(R.string.insights_ask_where),
        stringResource(R.string.insights_ask_changed),
        stringResource(if (hasSplit) R.string.insights_ask_set_aside else R.string.insights_ask_saved),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnswerMark(size = 56.dp)
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.insights_greeting),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.insights_greeting_text),
            style = MaterialTheme.typography.bodyLarge.copy(color = Gray, textAlign = TextAlign.Center),
        )
        Spacer(Modifier.height(24.dp))
        // As wide as the widest of them.
        Column(Modifier.width(IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { question -> Suggestion(question) { onSuggestion(question) } }
        }
    }
}

@Composable
private fun Suggestion(question: String, onClick: () -> Unit) {
    Text(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .outline(SoftOutline, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        text = question,
        style = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        ),
    )
}

/**
 * A question and as much of its answer as there is, by its [progress], as it's [shown], but for its amounts
 * while the app hides them: the question in its bubble, the answer's words on the page, its first sentence, the
 * answer itself, in bold, then its panels, those a screen lends drawn by [lent] and the salary splits' sliders on
 * their [splitStops], and under them Nivy's mark with the model that gave it, or what it's doing. Sent from this
 * page ([sentHere]), each part comes in as it's there, and so does what's still to be written once the page is back
 * from under another. The [first one][isFirst] is under the header, any other where the page fades out over it once
 * it's scrolled to. Only under the [last one][isLast], with others over it, it says that it goes on from them.
 */
@Composable
private fun Exchange(
    shown: ShownTurn,
    progress: AnswerProgress,
    isFirst: Boolean,
    isLast: Boolean,
    sentHere: Boolean,
    lent: LentPanels,
    splitStops: SplitStops,
    onSet: (InsightsEvent.SetInAnswer) -> Unit,
    onOpen: (SavedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val turn = shown.turn
    val scene = shown.scene.asShown(shown.given)
    // What's there as it's first on the page stays still, unless it's the question just sent.
    var moves by remember { mutableStateOf(sentHere && isLast) }
    LaunchedEffect(Unit) { if (progress.underway) moves = true }
    Column(modifier.padding(top = topGap(isFirst), bottom = FadeHeight)) {
        ComingIn(moves) { Question(turn, shown.given) }
        Spacer(Modifier.height(24.dp))
        scene.sentences.forEachIndexed { i, sentence ->
            ComingIn(moves) { comes ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                // TalkBack reads the answer itself as it comes; the rest is there to go through.
                Sentence(sentence, isAnswer = i == 0, readAsItComes = i == 0 && isLast && comes)
            }
        }
        ScenePanels(
            scene = scene,
            currency = shown.given.currency,
            lent = lent,
            splitStopOf = { at, panel -> SplitStop(splitStops, SplitPlace(turn.askedAt, at, panel)) },
            onSet = { at, path, value -> onSet(InsightsEvent.SetInAnswer(turn.askedAt, at, path, value)) },
            onOpen = onOpen,
            around = { panel -> ComingIn(moves) { panel() } },
        )
        if (scene.sentences.isNotEmpty()) Spacer(Modifier.height(24.dp))
        ComingIn(moves) {
            Status(turn.model, progress, goesOn = isLast && !isFirst, readAsItChanges = isLast && moves)
        }
    }
}

// Over what's asked: under the header as every page has it, and clear of the fade once it's scrolled to.
private fun topGap(isFirst: Boolean): Dp = if (isFirst) 16.dp else FadeHeight

// Rises a little into its place as it fades in, once, as a page does, if it [moves] as it's first here, which
// [content] is told.
@Composable
private fun ComingIn(moves: Boolean, content: @Composable ColumnScope.(comes: Boolean) -> Unit) {
    val comes = remember { moves }
    // Not from 0: TalkBack takes that for hidden, and wouldn't read what it reads as it comes.
    val come = remember { Animatable(if (comes) 0.01f else 1f) }
    LaunchedEffect(Unit) { come.animateTo(1f, appearTween()) }
    Column(
        modifier = Modifier.thenIf(comes) {
            // Read as it's drawn, so that coming in doesn't recompose it.
            graphicsLayer {
                alpha = come.value
                translationY = (1f - come.value) * 12.dp.toPx()
            }
        },
        content = { content(comes) },
    )
}

// When it was asked, then the question at the page's end, in a tint of the accent, as what the person did,
// and under it, in grey, what went with it ([wentWith]). An overview, asked for without a question, says so in
// its place. The amounts [given] in it are hidden while the app hides its own.
@Composable
private fun ColumnScope.Question(asked: SavedTurn, given: GivenAmounts) {
    GreyLine(askedWords(Instant.ofEpochMilli(asked.askedAt)), Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(12.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 56.dp, end = 16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        AsWideAsItsLines(
            modifier = Modifier
                .background(
                    color = Nivy.headerTintOver(MaterialTheme.colorScheme.background, ColorStrength.SOFT),
                    shape = MaterialTheme.shapes.extraLarge,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
                // As one with its words, or TalkBack finds a heading that reads nothing.
                .semantics(mergeDescendants = true) { heading() },
            text = asked.question?.let(given::shown) ?: stringResource(R.string.insights_overview),
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        GreyLine(modifier = Modifier.padding(end = 8.dp), text = wentWith(asked, given))
    }
}

// What went with a question: the period, with where the sliders of the answer before were ("Last 12 months,
// shopping a month at 120.00 EUR"), or, without any, how the period's totals go, once they're put together.
@Composable
@ReadOnlyComposable
private fun wentWith(asked: SavedTurn, given: GivenAmounts): String {
    val grouping = InsightsGrouping.entries.find { it.key == asked.totals?.grouping }
    return when {
        asked.set.isNotEmpty() -> asked.set.fold(asked.period) { all, set ->
            stringResource(R.string.buckets_list_more, all, setAt(set, given).withinWords())
        }
        grouping != null -> stringResource(R.string.insights_period_and_total, asked.period, unitWord(grouping))
        else -> asked.period
    }
}

/** A small grey line of the page's, on more than one where it has no room, all at the end. */
@Composable
internal fun GreyLine(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, textAlign = TextAlign.End),
    )
}

// A text on several lines takes all the width it's given: this one is as wide as its longest line, so that
// the bubble around it fits it.
@Composable
private fun AsWideAsItsLines(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Layout(content = { Text(text = text, style = style) }, modifier = modifier) { texts, constraints ->
        val lines = measurer.measure(text, style, constraints = Constraints(maxWidth = constraints.maxWidth))
        val longest = (0 until lines.lineCount).maxOf { lines.getLineRight(it) - lines.getLineLeft(it) }
        val width = (ceil(longest).toInt() + 1).coerceAtMost(constraints.maxWidth)
        val placed = texts.single().measure(Constraints(maxWidth = width))
        layout(placed.width, placed.height) { placed.place(0, 0) }
    }
}

// A sentence of the answer on the page: the one that [answers][isAnswer] in bold, what it rests on after it.
@Composable
private fun Sentence(text: String, isAnswer: Boolean, readAsItComes: Boolean) {
    val typography = MaterialTheme.typography
    Text(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .thenIf(readAsItComes) { semantics { liveRegion = LiveRegionMode.Polite } },
        text = text,
        style = (if (isAnswer) typography.titleMedium else typography.bodyLarge)
            .copy(color = MaterialTheme.colorScheme.onSurface),
    )
}

// Nivy's mark with, beside it, the model that's asked, by its short name, and what it's doing until it's
// done, or that it broke off, the mark then in grey; under a whole answer that [goesOn] from those over it,
// that it does. TalkBack reads it as it changes, for one sent from this page ([readAsItChanges]).
@Composable
private fun Status(model: String, progress: AnswerProgress, goesOn: Boolean, readAsItChanges: Boolean) {
    val name = InsightsSettings.shortName(model)
    val writtenBy = stringResource(R.string.insights_on_openrouter, name)
    val (text, under) = when (progress) {
        AnswerProgress.Waiting ->
            stringResource(R.string.insights_waiting, name) to stringResource(R.string.insights_waiting_text)
        AnswerProgress.Writing -> stringResource(R.string.insights_writing, name) to null
        AnswerProgress.Stopped -> stringResource(R.string.insights_stopped) to writtenBy
        AnswerProgress.Whole ->
            writtenBy to if (goesOn) stringResource(R.string.insights_goes_on) else null
    }
    FromNivy(
        working = progress == AnswerProgress.Waiting || progress == AnswerProgress.Writing,
        color = if (progress == AnswerProgress.Stopped) Gray else Nivy,
        modifier = Modifier.thenIf(readAsItChanges) {
            semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        },
    ) {
        Text(
            text = text,
            style = if (progress == AnswerProgress.Waiting || progress == AnswerProgress.Stopped) {
                MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
            } else {
                MaterialTheme.typography.labelMedium.copy(color = Gray)
            },
        )
        if (under != null) {
            Spacer(Modifier.height(4.dp))
            Text(text = under, style = MaterialTheme.typography.labelMedium.copy(color = Gray))
        }
    }
}

// Why there's no answer, and what to do about it: the question is back in its box.
@Composable
private fun Failure(failure: InsightsFailure, isFirst: Boolean, modifier: Modifier = Modifier) {
    val (title, text) = failure.words()
    Box(modifier.padding(top = topGap(isFirst), bottom = FadeHeight)) {
        FromNivy(
            working = false,
            color = Gray,
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            alignment = Alignment.Top,
        ) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            stringResource(text).lines().forEach { line ->
                Spacer(Modifier.height(4.dp))
                Text(text = line, style = MaterialTheme.typography.bodyMedium.copy(color = Gray))
            }
        }
    }
}

// What Nivy says of a question itself: its mark at the page text's edge, and [words] beside it.
@Composable
private fun FromNivy(
    working: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    alignment: Alignment.Vertical = Alignment.CenterVertically,
    words: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.padding(horizontal = 24.dp), verticalAlignment = alignment) {
        AnswerMark(size = 24.dp, working = working, color = color)
        Spacer(Modifier.width(16.dp))
        Column(content = words)
    }
}
