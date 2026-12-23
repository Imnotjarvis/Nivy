package com.nivy.data.insights

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.Test

class SystemPromptTest {
    @Test
    fun `the answer has to answer, rest on the payload's figures, and advise only where it's asked to`() {
        SystemPrompt shouldContain "- Answer what the person asks, straight away and in your own words"
        SystemPrompt shouldContain "- Every sentence has to follow from the payload's figures"
        SystemPrompt shouldContain "- Each sentence makes sense without the others, as the app may leave one out"
        SystemPrompt shouldContain "- Judge only against the person's own figures"
        SystemPrompt shouldContain "- Say what the person could do only when they ask what to do"
        SystemPrompt shouldContain "- Without a question, and in panels always, state facts and never advise"
        // and each role a sentence can have is explained
        AnswerRole.entries.forEach { SystemPrompt shouldContain "\n  \"${it.key}\": " }
    }

    @Test
    fun `the rules for the answer come first, then those for panels`() {
        // when
        val prompt = systemPrompt(ModelsKinds)

        // then
        prompt shouldStartWith "$SystemPrompt\n\nPanels\n- After the answer, return the panels that show it"
        prompt shouldContain "A value is exactly one placeholder, {id}, {calc:...}, {calcPct:...} or " +
            "{calcCount:...}, and nothing else. It stands for an amount, a share or a count, never for a text."
        kindsIn(prompt) shouldBe listOf(
            "finding", "tiles", "bars", "shares", "rows", "split", "budgets", "progress",
            "pairedBars", "savedBars", "rateLine", "stackedBars", "budgetTrack", "addedUp",
        )
        prompt shouldNotContain NivysOwn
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
