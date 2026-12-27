package com.nivy.data.insights

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class SystemPromptTest {
    @Test
    fun `the answer has to answer, rest on the payload's figures, and advise only where it's asked to`() {
        AnswerRules shouldContain "- Answer what the person asks, straight away and in your own words"
        AnswerRules shouldContain "- Every sentence has to follow from the payload's figures"
        AnswerRules shouldContain "- Each sentence makes sense without the others, as the app may leave one out"
        AnswerRules shouldContain "- Judge only against the person's own figures"
        AnswerRules shouldContain "- Say what the person could do only when they ask what to do"
        AnswerRules shouldContain "- Without a question, and in panels always, state facts and never advise"
        // and each role a sentence can have is explained
        AnswerRole.entries.forEach { AnswerRules shouldContain "\n  \"${it.key}\": " }
    }

    @Test
    fun `it goes from the totals to the parts of an answer, then to Nivy's own panels`() {
        // when
        val prompt = systemPrompt(ModelsKinds)

        // then
        prompt shouldStartWith "You answer questions for Nivy, a money manager, from a JSON payload of one person's " +
            "totals. Each answer is a few sentences and what shows them, made of the parts below.\n\n$AnswerRules\n\n"
        sections(prompt).map { it.first() } shouldBe listOf(
            "The payload", "Numbers", "The answer", "The chat", "What you write", "How it should look", "The parts",
            "NivyPanel's panels",
        )
        prompt shouldContain "A value is exactly one placeholder, {id}, {calc:...}, {calcPct:...} or " +
            "{calcCount:...}, and nothing else. It stands for an amount, a share or a count, never for a text."
        kindsIn(prompt) shouldBe listOf(
            "finding", "tiles", "bars", "shares", "rows", "split", "budgets", "progress",
            "pairedBars", "savedBars", "rateLine", "stackedBars", "budgetTrack", "addedUp",
        )
        prompt shouldNotContain NivysOwn
        // No schema goes with a question, so nothing speaks of one.
        listOf("schema", "Every panel has every field", "null for rate").forEach { prompt shouldNotContain it }
    }

    @Test
    fun `a question goes on from those before it, and from where the sliders are`() {
        section("The chat") shouldBe listOf(
            "- The person asks one question after another about the same totals. A question may lean on the ones " +
                """before it ("and in October?", "what if it was 300?"): read it with them, and answer only what's """ +
                "new. The first sentence says what the new thing does, as whether what they save still covers the " +
                "trip, with the figure that decides it, never again what an earlier answer said.",
            """- "Set now" under a question is what the person's sliders are set to: {set.shopping} is that """ +
                "amount. Go on from it, not from what an earlier answer had.",
            "- A number the person typed in any question of the chat counts as typed.",
        )
    }

    @Test
    fun `an answer is written as messages, a JSON object a line, in the shapes the app reads`() {
        // when
        val rules = section("What you write")

        // then
        rules.filter { it.startsWith("{") }.map { it.replace(", ...]", "]") }.map(Json::parseToJsonElement)
            .map { (it.jsonObject - "version").keys.single() } shouldBe
            listOf("createSurface", "updateDataModel", "updateComponents")
        rules.first() shouldStartWith "- A2UI messages, version v0.9, one JSON object a line, nothing around them: " +
            "createSurface with surfaceId a1 for the first answer, a2 for the second and so on, and catalogId " +
            "nivy/insights/1;"
        rules.single { it.startsWith("- When the question changes what a panel of an earlier") } shouldContain
            "change that panel rather than write it again: after your own answer's words, one more updateComponents " +
            "with the earlier answer's surfaceId and only the parts that change, whole, under their old ids."
        rules.last() shouldContain "{set.NAME} is what a Slider bound to /set/NAME is set to, an amount"
        rules.last() shouldContain "which then follows the slider, but never in a NivyPanel, which doesn't follow " +
            "one: write the typed amount there, as {calc:150}."
    }

    @Test
    fun `how an answer should look is what the trials settled on`() {
        section("How it should look").map { it.removePrefix("- ") }.zip(
            listOf(
                "Start from what the question asks, and take the part made for it: where money went, Flow, or Hundred",
                "Most answers have a panel: leave it out only when the answer is one figure",
                "Whether something can be bought is settled by the balance: the first sentence says what's left " +
                    "of it after, once what's planned is paid: ahead.end less the price, or balance.now less the " +
                    "price where there's no ahead. Never take planned payments off the balance yourself",
                "When the question puts an amount aside for something, count that amount alone",
                "One panel shows one idea, with one chart. One panel is enough for most questions",
                "Pick out one thing at most, the one the answer's first sentence is about",
                "Parts come to their whole: name what's left over as one more part, The rest",
                "The words on the page answer; the finding says what the chart shows. Never the same thing twice",
                "Before you call anything the highest, the lowest, the first, the only or every one, go through",
                "Words that read {set.NAME}, the answer's sentences too, have to stay true wherever it's set: when " +
                    "they say below, above, more or left, write by how much as a formula, and the app stops " +
                    "the slider where that ends.",
                "Labels in Flow and Bridge are 12 characters at most, titles 2 to 5 words",
                "You choose what's shown and in what order. Nivy chooses colours, sizes and type",
            ),
        ).forEach { (rule, start) -> rule shouldStartWith start }
        section("How it should look") shouldHaveSize 12
    }

    @Test
    fun `each part has a line with its properties, those it needs first`() {
        section("The parts").map { line -> partIn(line) to propertiesIn(line) } shouldBe listOf(
            "Answer" to listOf("children"),
            "Sentence" to listOf("text", "role"),
            "Panel" to listOf("title", "children", "legend?", "finding?", "note?"),
            "Figures" to listOf("items"),
            "Flow" to listOf("whole", "parts"),
            "Bridge" to listOf("from", "changes", "to"),
            "Course" to listOf("adds", "months", "now?", "tried?", "once?"),
            "Hundred" to listOf("whole", "parts"),
            "Compare" to listOf("before", "after", "rows"),
            "Slider" to listOf("label", "value", "most"),
            "Choice" to listOf("options", "value"),
            "Link" to listOf("label", "opens"),
            "NivyPanel" to listOf("panel"),
        )
    }

    @Test
    fun `what happens once in a course is in one of the months ahead, from the one after this`() {
        section("The parts").single { partIn(it) == "Course" } shouldContain
            "month: string (YYYY-MM, one of the months ahead, which start with the month after this one; something " +
            "bought now goes in that first one)"
    }

    @Test
    fun `a link opens the expenses of a category or all of them, of the period or of a bucket of it`() {
        section("The parts").single { partIn(it) == "Link" } shouldContain
            "its context {screen: category|spending, id, bucket}: id a category's, as c.1, only for category; " +
            "bucket a bucket's key, left out for the whole period"
    }

    @Test
    fun `only the kinds offered are listed, in the catalog's order, whatever order they come in`() {
        // when
        val prompt = systemPrompt(linkedSetOf(PanelKind.Progress, PanelKind.Finding, PanelKind.Bars))

        // then
        kindsIn(prompt) shouldBe listOf("finding", "bars", "progress")
        listOf("- tiles:", "- shares:", "- rows:", "- split:", "- budgets:").forEach { prompt shouldNotContain it }
    }

    @Test
    fun `the kinds Nivy fills come after the model's, under rules of their own`() {
        // when
        val prompt = systemPrompt(PanelKind.entries.toSet())

        // then
        val (models, nivys) = prompt.split("\n$NivysOwn", limit = 2)
        models shouldBe systemPrompt(ModelsKinds)
        nivys shouldContain "never say what one shows, in the answer or in another panel"
        nivys.substringAfter("\nThe kinds:\n").lines().map(::keyIn) shouldBe listOf(
            "line", "stackedArea", "shift", "punchCard", "calendar", "outlook", "monthBalance", "dailyBars", "pace",
            "spendingLeft", "salaryBars", "bucketsHeld", "nextDays", "accountValue", "whatIfSavings", "pressure",
            "room",
        )
    }

    @Test
    fun `each kind's rules say what it holds, bars and shares never below zero`() {
        // when
        val prompt = systemPrompt(PanelKind.entries.toSet())

        // then
        prompt shouldContain """- finding: a finding and its notes, no chart; its title may be ""."""
        prompt shouldContain "- bars: one series over the buckets (series: [its id]), one bucket picked out " +
            "with highlight or none; or 2 to 12 items of one measure, one picked out by its value or none. " +
            "No value below zero."
        prompt shouldContain "- shares: 2 to 8 items, amounts none below zero, the parts of the amount in against"
        prompt shouldContain "- split: this month's salary split; with rate, the share of the salary the person " +
            "typed to set aside, as a fraction (0.4 for 40%), it shows the split with that share set aside beside " +
            "the split now. With rate, Nivy writes its title, finding and notes, and the person can try other " +
            """shares on it: leave its title and finding "" and its notes []."""
        prompt shouldContain "- progress: one item, what's built up, against a goal of the same measure in " +
            "against, such as saved a month on average against {calc:split.salary*0.4}, or the balance against " +
            "the {calc:5000} they typed; never spending against a limit, which is budgets."
        prompt shouldContain "- pairedBars: income beside spending in each bucket. Nivy takes both series: series " +
            "stays []."
        prompt shouldContain "- stackedBars: each bucket's spending in parts: series [fixed, chosen], which Nivy " +
            "names Fixed and Flexible, or 2 to 6 categories' ids ([c.1, c.2])."
        prompt shouldContain "- budgetTrack: one budget's spending each month against its amount a month, red " +
            "where it went over; a month the period cuts short is set against the share of it for its days, and " +
            "this month against all of it. series: [its id] ([budget.1])."
    }

    @Test
    fun `a kind Nivy fills says what it shows, and how to write the month or the amounts it takes`() {
        // when
        val prompt = systemPrompt(PanelKind.entries.toSet())

        // then
        prompt shouldContain """month: its key (2026-11), or "" for the period's last."""
        prompt shouldContain "change: what it adds to each month's spending, as the person typed it ({calc:250}), " +
            "below zero for less ({calc:-250}), a month's part of an amount a year ({calc:-1200/12}), or worked " +
            "out ({calc:split.salary*0.1}); never a change in income."
        prompt shouldContain """against: the floor as the person typed it ({calc:3000}), or "" for zero; """ +
            """change: the price they typed ({calc:1400}), or ""."""
    }

    // The lines under the prompt's [title], without it.
    private fun section(title: String): List<String> =
        sections(systemPrompt(ModelsKinds)).single { it.first() == title }.drop(1)

    // The prompt's sections, each a title and its lines, after the line that says what it's for.
    private fun sections(prompt: String): List<List<String>> = prompt.split("\n\n").drop(1).map { it.lines() }

    private fun partIn(line: String): String = line.removePrefix("- ").substringBefore(" {")

    // The properties of a part itself, in the order they're listed: not those of what's in them.
    private fun propertiesIn(line: String): List<String> {
        val properties = mutableListOf<String>()
        var depth = 0
        var name = ""
        for (char in line.removePrefix("- ${partIn(line)} ")) {
            when (char) {
                '{', '[', '(' -> depth++
                '}', ']', ')' -> depth--
                ':' -> if (depth == 1) properties += name.trim()
            }
            if (depth == 0) break
            name = if (depth == 1 && char !in "{,)]}") name + char else ""
        }
        return properties
    }

    // The keys of the kinds the prompt lists for the model to fill, in its order.
    private fun kindsIn(prompt: String): List<String> =
        prompt.substringAfter("\nThe kinds:\n").substringBefore("\n$NivysOwn").lines().map(::keyIn)

    private fun keyIn(line: String): String = line.removePrefix("- ").substringBefore(":")

    private companion object {
        val ModelsKinds = PanelKind.entries.filterTo(LinkedHashSet()) { it.filledBy == PanelFiller.Model }

        // How the rules of the kinds Nivy fills start.
        const val NivysOwn = "The kinds Nivy fills\n"
    }
}
