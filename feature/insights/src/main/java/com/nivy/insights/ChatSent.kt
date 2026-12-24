package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.draw.GivenAmounts
import com.nivy.ui.R

// What's sent of the chat with its next question, as What's sent lists it, over the totals' groups.

/**
 * What [goesAlong] of the chat: its earlier questions, the oldest first, each with the period it was asked of and
 * where the sliders were that went with it, those over other totals marked, as only the words of their answers
 * go; then where the sliders of the last answer are. Nothing of a chat that's empty.
 */
@Composable
@ReadOnlyComposable
internal fun chatGroups(goesAlong: GoesAlong): List<SentGroup> {
    val turns = (goesAlong.overOthers + goesAlong.answered).sortedBy { it.askedAt }
    if (turns.isEmpty()) return emptyList()
    val questions = SentGroup(
        title = stringResource(R.string.insights_this_chat),
        lines = listOfNotNull(
            stringResource(R.string.insights_chat_sent),
            stringResource(R.string.insights_chat_sent_in_words).takeIf { goesAlong.overOthers.isNotEmpty() },
        ),
        rows = turns.map { turn ->
            val given = goesAlong.givenBy(turn)
            SentRow(
                title = turn.question?.let(given::shown) ?: stringResource(R.string.insights_overview),
                value = turn.period,
                note = if (turn in goesAlong.overOthers) {
                    stringResource(R.string.insights_over_other_totals)
                } else {
                    slidersAt(turn, given)
                },
                wraps = true,
            )
        },
    )
    val given = goesAlong.givenBy(turns.last())
    val sliders = SentGroup(
        title = stringResource(R.string.insights_sliders_sent),
        lines = listOf(stringResource(R.string.insights_sliders_sent_line)),
        rows = goesAlong.set.map { slider ->
            SentRow(given.shown(slider.label), shownAmount(slider.amount, given.currency), wraps = true)
        },
    )
    return listOfNotNull(questions, sliders.takeIf { it.rows.isNotEmpty() })
}

// Where the sliders were that went with a question: "Shopping a month at 120.00 EUR"; null without any.
@Composable
@ReadOnlyComposable
private fun slidersAt(turn: SavedTurn, given: GivenAmounts): String? =
    turn.set.map { setAt(it, given) }.reduceOrNull { all, set -> stringResource(R.string.buckets_list_more, all, set) }

/** Where a slider was [set], in the words it's read by: "Shopping a month at 120.00 EUR". */
@Composable
@ReadOnlyComposable
internal fun setAt(set: SavedSet, given: GivenAmounts): String =
    stringResource(R.string.insights_set_at, given.shown(set.label), shownAmount(set.amount, given.currency))
