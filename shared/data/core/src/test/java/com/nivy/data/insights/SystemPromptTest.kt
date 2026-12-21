package com.nivy.data.insights

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.Test

class SystemPromptTest {
    @Test
    fun `with no kinds offered, the prompt is the facts' prompt alone, as it was before panels`() {
        systemPrompt(emptySet()) shouldBe SystemPrompt
    }

    @Test
    fun `with kinds offered, the facts' prompt comes first as it is, then the rules for panels`() {
        // when
        val prompt = systemPrompt(PanelKind.InSharedComponents)

        // then
        prompt shouldStartWith "$SystemPrompt\n\nPanels\n- Besides the facts, return panels"
        prompt shouldContain "With panels, the facts are the answer in words, up to 4"
        prompt shouldContain "A value is exactly one placeholder, {id}, {calc:...} or {calcPct:...}, and nothing else."
        kindsIn(prompt) shouldBe listOf("finding", "tiles", "bars", "shares", "rows", "split", "budgets", "progress")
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
    fun `each kind's rules say what it holds, bars and shares never below zero`() {
        // when
        val prompt = systemPrompt(PanelKind.InSharedComponents)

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
            "against, such as saved a month on average against {calc:split.salary*0.4}; never spending against " +
            "a limit, which is budgets."
    }

    @Test
    fun `a kind Insights doesn't draw is never listed, even when asked for`() {
        // when
        val prompt = systemPrompt(setOf(PanelKind.Finding, PanelKind.Room, PanelKind.Pace))

        // then
        kindsIn(prompt) shouldBe listOf("finding")
    }

    // The keys of the kinds the prompt lists, in its order.
    private fun kindsIn(prompt: String): List<String> =
        prompt.substringAfter("\nThe kinds:\n").lines().map { it.removePrefix("- ").substringBefore(":") }
}
