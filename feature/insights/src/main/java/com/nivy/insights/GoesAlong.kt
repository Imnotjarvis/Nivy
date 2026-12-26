package com.nivy.insights

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.AnsweredQuestion
import com.nivy.data.insights.AskedChat
import com.nivy.data.insights.AskedOverOthers
import com.nivy.data.insights.AskedQuestion
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.draw.GivenAmounts
import com.nivy.insights.scene.draw.givenBy
import com.nivy.insights.scene.goingAlong
import com.nivy.insights.scene.sceneOf
import com.nivy.insights.scene.set
import com.nivy.insights.scene.surfacesOf
import com.nivy.insights.scene.writtenAgain

/**
 * What of a [chat], its turns whose answers are whole, the oldest first, goes with its next question over the
 * [totals], by what a turn names them: its last turns ([goingAlong]), whichever totals they're over. What's sent
 * lists it, and it's what's sent ([asking]), so the two never say different things.
 */
internal class GoesAlong(private val chat: List<SavedTurn>, totals: String) {
    private val surfaces = surfacesOf(chat, totals)

    /** Of those turns, the ones over the same totals, the oldest first, whose answers go in full. */
    val answered: List<SavedTurn> = surfaces.values.toList()

    /** Of those turns, the ones over other totals, the oldest first, whose answers go in words. */
    val overOthers: List<SavedTurn> = chat.goingAlong().filter { it.totals?.id != totals }

    /** Where the sliders of the last answer are. */
    val set: List<SavedSet> = slidersIn(chat)

    /** What the person gave by a [turn] of the chat, whose amounts are hidden with the app's own. */
    fun givenBy(turn: SavedTurn): GivenAmounts = givenBy(turn, chat)

    /**
     * The question [asked] next with all that's sent: the [payload], the [kinds] of panels offered, and this. A model
     * reads every number with a dot, whichever format the app writes them in.
     */
    fun asking(asked: SavedTurn, payload: String, kinds: Set<PanelKind>) = AskedChat(
        payload = payload,
        kinds = kinds,
        asked = AskedQuestion(asked.question, asked.set),
        before = surfaces.map { (surface, turn) ->
            AnsweredQuestion(AskedQuestion(turn.question, turn.set), writtenAgain(surface, surfaces))
        },
        overOthers = overOthers.map {
            AskedOverOthers(it.question, it.period, sceneOf(it, chat, NumberDisplayFormat.POINT).sentences)
        },
    )
}

/** Where the sliders of the last answer of a [chat] are, which goes with its next question. */
internal fun slidersIn(chat: List<SavedTurn>): List<SavedSet> =
    chat.lastOrNull()?.let { sceneOf(it, chat).set }.orEmpty()
