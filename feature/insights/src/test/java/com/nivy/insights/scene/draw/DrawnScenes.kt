package com.nivy.insights.scene.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedLink
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
import com.nivy.insights.lentBy
import com.nivy.insights.rememberSplitStop
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.answered
import com.nivy.insights.scene.children
import com.nivy.insights.scene.part
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.sceneOf
import com.nivy.insights.scene.with
import com.nivy.wallet.NivyPreview
import kotlinx.coroutines.runBlocking

// Chats whose last answers' panels are drawn, each read from what a model writes, so that no figure in a picture
// was typed: the sample chat, and answers with the parts and the lengths it doesn't have.

/** The sample chat after each of its questions, one after another. */
internal fun sampleChats(): List<List<SavedTurn>> = runBlocking { sampleChat(turns = 4) }.let { chat ->
    chat.indices.map { chat.take(it + 1) }
}

/** The answer that shows the same figures two ways, on the view it opens on, and on the other. */
internal fun twoViews(): List<List<SavedTurn>> = runBlocking {
    val chat = emptyList<SavedTurn>().andAsked("What did November go on?", replyAt("chat/two-views"))
    listOf(chat, listOf(chat.single().with(scene = 0, path = "view/what", value = 1.0)))
}

/** An answer with a course of only what's tried. */
internal fun bike(): List<SavedTurn> = runBlocking {
    emptyList<SavedTurn>().andAsked("How long to save 2,400 for a bike at 200 a month?", replyAt("replies/bike"))
}

/** An answer with a course of what's bought now, in the month still running, against things as now. */
internal fun boughtNow(): List<SavedTurn> = runBlocking {
    val course = part(
        "k1",
        "Course",
        """"adds":"Saved","months":12,"now":{"label":"As now","eachMonth":"{saved.avg}"},""" +
            """"tried":{"label":"With the laptop","eachMonth":"{saved.avg}"},""" +
            """"once":{"label":"Laptop","month":"2026-12","amount":"{calc:1500}"}""",
    )
    val panel = part("p1", "Panel", """"title":"A laptop now",${children("k1")}""")
    emptyList<SavedTurn>().andAsked("Can I afford a 1,500 laptop?", answered(listOf("p1"), panel, course))
}

/** An answer with one of Nivy's own panels over a flow with a legend, a finding and a note. */
internal fun yearInParts(): List<SavedTurn> = runBlocking {
    emptyList<SavedTurn>().andAsked("How did this year go?", replyAt("replies/year-in-parts"))
}

/**
 * An answer over a life a thousand times as dear as the sample's, its amounts of up to seven digits: names as long
 * as people give them, a part of nothing, one too small for a square, amounts that didn't change, one that wasn't
 * there before, and changes both ways, small beside the rest.
 */
internal fun longAndLarge(): List<SavedTurn> = runBlocking {
    emptyList<SavedTurn>().andAsked("What does a month go on?", LongAndLarge, payload = InThousands)
}

private val InThousands = InsightsSample.Payload.run {
    fun List<Double>.inThousands() = map { it * 1_000 }
    copy(
        income = income.inThousands(),
        spending = spending.inThousands(),
        categories = categories.map { it.copy(values = it.values.inThousands()) },
    )
}

private fun row(label: String, vararg properties: String): String =
    listOf(""""label":"$label"""", *properties).joinToString(",", "{", "}")

private fun worth(amount: String): String = """"value":"$amount""""

private const val Picked = """"tone":"picked""""

private val LongAndLarge: String get() = answered(
    listOf("p1", "p2", "p3", "p4"),
    part("p1", "Panel", """"title":"Where all of the income went","legend":"{income.2026-11}",${children("f1")}"""),
    part(
        "f1",
        "Flow",
        """"whole":${row("Income", worth("{income.2026-11}"))},"parts":[""" +
            listOf(
                row("Home and food", worth("{calc:c.1.2026-11+c.2.2026-11}")),
                row("Rent and service charges", worth("{c.1.2026-11}"), """"from":"Home and food""""),
                row("Groceries and household", worth("{c.2.2026-11}"), """"from":"Home and food""""),
                row("Gifts", worth("{calc:c.1.2026-11-c.1.2026-10}"), """"from":"Home and food""""),
                row("Everything else", worth("{calc:spending.2026-11-c.1.2026-11-c.2.2026-11}")),
                row("Shopping", worth("{c.3.2026-11}"), """"from":"Everything else"""", Picked),
                row(
                    "Subscriptions, insurance and the car",
                    worth("{calc:spending.2026-11-c.1.2026-11-c.2.2026-11-c.3.2026-11}"),
                    """"from":"Everything else"""",
                ),
                row("Saved", worth("{saved.2026-11}"), """"tone":"kept""""),
            ).joinToString(",", postfix = "]"),
    ),
    part("p2", "Panel", """"title":"What lifted it",${children("b1", "g1")},"note":"Rent stayed as it was""""),
    part(
        "b1",
        "Bridge",
        """"from":${row("October", worth("{spending.2026-10}"))},"changes":[""" +
            listOf(
                row("Shopping", worth("{calc:c.3.2026-11-c.3.2026-10}"), Picked),
                row("Groceries", worth("{calc:c.2.2026-11-c.2.2026-10}")),
                row(
                    "Everything else",
                    worth(
                        "{calc:spending.2026-11-spending.2026-10-(c.3.2026-11-c.3.2026-10)-" +
                            "(c.2.2026-11-c.2.2026-10)}",
                    ),
                ),
            ).joinToString(",", postfix = "]") + ""","to":${row("November", worth("{spending.2026-11}"))}""",
    ),
    part(
        "g1",
        "Figures",
        """"items":[""" + listOf(
            row("Spent", worth("{spending.2026-11}"), """"note":"{spending.2026-10} in {2026-10}""""),
            row("Saved", worth("{saved.2026-11}")),
            row("Purchases", worth("{purchases.2026-11}")),
        ).joinToString(",", postfix = "]"),
    ),
    part("p3", "Panel", """"title":"With a car",${children("k1")}"""),
    part(
        "k1",
        "Course",
        """"adds":"Saved","months":18,"now":{"label":"As now","eachMonth":"{saved.2026-11}"},""" +
            """"tried":{"label":"With the car and its costs","eachMonth":"{calc:saved.2026-11-c.2.2026-11}"},""" +
            """"once":{"label":"The car, second hand","month":"2028-02","amount":"{calc:c.1.2026-11}"}""",
    ),
    part("p4", "Panel", """"title":"",${children("m1", "c1")}"""),
    part(
        "m1",
        "Compare",
        """"before":"{2026-10}","after":"{2026-11}","rows":[""" + listOf(
            row("Rent and service charges", """"was":"{c.1.2026-10}","now":"{c.1.2026-11}""""),
            row("Shopping", """"was":"{c.3.2026-10}","now":"{c.3.2026-11}"""", Picked),
            row("Groceries and household", """"was":"{c.2.2026-10}","now":"{c.2.2026-11}""""),
            row("Holidays", """"was":"{calc:c.1.2026-11-c.1.2026-10}","now":"{calc:c.3.2026-11-c.3.2026-10}""""),
        ).joinToString(",", postfix = "]"),
    ),
    part(
        "c1",
        "Choice",
        """"value":{"path":"/view/by"},"options":[{"label":"Every hundred","child":"h1"},""" +
            """{"label":"Comparisons","child":"m1"}]""",
    ),
    part(
        "h1",
        "Hundred",
        """"whole":"{income.2026-11}","parts":[""" + listOf(
            row("Rent and service charges", worth("{c.1.2026-11}")),
            row("Shopping", worth("{c.3.2026-11}"), Picked),
            row("Groceries and household", worth("{c.2.2026-11}")),
            row("Presents", worth("{calc:c.2.2026-10-c.2.2026-11}")),
            row("Saved", worth("{saved.2026-11}"), """"tone":"kept""""),
        ).joinToString(",", postfix = "]"),
    ),
)

/**
 * The panels of the last answer of each of the [chats], under each other on the page's color, as the page has them.
 * What's set or opened on them is told, as the page is.
 */
@Composable
internal fun DrawnPanels(
    chats: List<List<SavedTurn>>,
    theme: Theme = Theme.LIGHT,
    onSet: (scene: Int, path: String, value: Double) -> Unit = { _, _, _ -> },
    onOpen: (SavedLink) -> Unit = {},
) {
    val splitStop = rememberSplitStop()
    NivyPreview(theme = theme, timeProvider = FixedTimeProvider(InsightsSample.Now)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            chats.forEach { chat ->
                ScenePanels(
                    scene = sceneOf(chat.last(), chat).asShown(givenBy(chat.last(), chat)),
                    currency = InsightsSample.Payload.currency,
                    lent = lentBy(),
                    splitStopOf = { _, _ -> splitStop },
                    onSet = onSet,
                    onOpen = onOpen,
                )
            }
        }
    }
}
