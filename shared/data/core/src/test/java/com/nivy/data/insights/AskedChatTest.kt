package com.nivy.data.insights

import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/** What a question is sent as: the exact messages, each by who says it. */
class AskedChatTest {
    private val phoneLanguage = Locale.getDefault()

    @After
    fun speakPhoneLanguage() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a first question goes after the totals, in one message`() {
        messagesOf(chat(AskedQuestion("Where does my money go?"))) shouldBe listOf(
            Rules,
            ChatMessage("user", "$Payload\n\nThe person asks: Where does my money go?"),
        )
    }

    @Test
    fun `without a question, the model is asked for an overview`() {
        listOf(null, "", "  \n").forEach { question ->
            messagesOf(chat(AskedQuestion(question))) shouldBe listOf(
                Rules,
                ChatMessage(
                    "user",
                    "$Payload\n\nNo question: give an overview of what stands out in these totals.",
                ),
            )
        }
    }

    @Test
    fun `the third question of a chat goes after the first two and their replies, the totals once, at the start`() {
        // given: a slider in each answer, one of them left at a part of a euro
        val chat = chat(
            asked = AskedQuestion(
                "And with a trip in March?",
                listOf(SavedSet("shopping", "Shopping a month", 120.5), SavedSet("trip", "The trip", 1_200.0)),
            ),
            before = listOf(
                AnsweredQuestion(AskedQuestion(null), reply = "First reply"),
                AnsweredQuestion(
                    AskedQuestion(" What if I spent 300 on shopping? ", listOf(SavedSet("rent", "Rent", 1_250_000.0))),
                    reply = "Second reply\nOn two lines",
                ),
            ),
        )

        // then
        messagesOf(chat) shouldBe listOf(
            Rules,
            ChatMessage("user", "$Payload\n\nNo question: give an overview of what stands out in these totals."),
            ChatMessage("assistant", "First reply"),
            ChatMessage("user", "The person asks: What if I spent 300 on shopping?\nSet now: {set.rent} is 1250000"),
            ChatMessage("assistant", "Second reply\nOn two lines"),
            ChatMessage(
                "user",
                "The person asks: And with a trip in March?\nSet now: {set.shopping} is 120.5, {set.trip} is 1200",
            ),
        )
    }

    @Test
    fun `what was asked over other totals goes in words, between the totals and the first message`() {
        // given
        val others = listOf(
            AskedOverOthers(
                question = "Where does my money go?",
                period = "Last 3 months",
                sentences = listOf("Most of it goes on Rent, 650.00\u00A0EUR a month", "Shopping is next"),
            ),
            AskedOverOthers(question = null, period = "This month", sentences = listOf("Spending is down")),
        )
        val inWords = """
            Asked before, over other totals, which are gone:
            - Where does my money go? (Last 3 months)
              - Most of it goes on Rent, 650.00${'\u00A0'}EUR a month
              - Shopping is next
            - An overview (This month)
              - Spending is down
        """.trimIndent()

        // then
        messagesOf(chat(AskedQuestion("And over the year?"), overOthers = others)) shouldBe listOf(
            Rules,
            ChatMessage("user", "$Payload\n\n$inWords\n\nThe person asks: And over the year?"),
        )
        // and before the first question over the same totals, not the last
        val before = listOf(AnsweredQuestion(AskedQuestion("And over the year?"), reply = "First reply"))
        messagesOf(chat(AskedQuestion("Why?"), before, others)) shouldBe listOf(
            Rules,
            ChatMessage("user", "$Payload\n\n$inWords\n\nThe person asks: And over the year?"),
            ChatMessage("assistant", "First reply"),
            ChatMessage("user", "The person asks: Why?"),
        )
    }

    @Test
    fun `a slider's amount goes in plain digits, however large or small`() {
        // given
        val amounts = listOf(0.0, 5.0, 100.0, 99.99, 10_000_000.0, 123_456_789.5, 0.000000001)

        // when
        val asked = messagesOf(chat(AskedQuestion("Why?", amounts.map { SavedSet("a", "A", it) }))).last().content

        // then
        asked.substringAfter("Set now: ").split(", ").map { it.substringAfter(" is ") } shouldBe
            listOf("0", "5", "100", "99.99", "10000000", "123456789.5", "0.000000001")
    }

    @Test
    fun `a slider's amount goes with a dot and in 0-9 from a phone in any language`() {
        listOf(Locale.GERMANY, Locale.forLanguageTag("ar-EG"), Locale.forLanguageTag("hi-IN-u-nu-deva")).forEach {
            // given
            Locale.setDefault(it)

            // then
            messagesOf(chat(AskedQuestion("Why?", listOf(SavedSet("cap", "A cap", 1_250.5))))).last().content shouldBe
                "$Payload\n\nThe person asks: Why?\nSet now: {set.cap} is 1250.5"
        }
    }

    private fun chat(
        asked: AskedQuestion,
        before: List<AnsweredQuestion> = emptyList(),
        overOthers: List<AskedOverOthers> = emptyList(),
    ) = AskedChat(Payload, Kinds, asked, before, overOthers)

    private companion object {
        const val Payload = """{"version":1,"currency":"EUR"}"""
        val Kinds = setOf(PanelKind.Finding, PanelKind.Bars, PanelKind.Line)
        val Rules = ChatMessage("system", systemPrompt(Kinds))
    }
}
