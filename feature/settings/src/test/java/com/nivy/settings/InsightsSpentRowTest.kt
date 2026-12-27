package com.nivy.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.Role
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What the row on Insights' key's charge reads, in each state of it, and that it's only read. */
class InsightsSpentRowTest : PageTapTest() {
    @Test
    fun `what the key was charged is only read, as one text, unlike the rows over it`() {
        // given
        val roles = mutableListOf<Role?>()

        // when
        section(InsightsSpent.Known(0.0123), { listOf(Spent, "Model").mapTo(roles) { roleOf(it) } })

        // then
        words.takeLast(3) shouldBe listOf(Spent, AllCharged, "0.012\u00A0USD")
        roles shouldBe listOf(null, Role.Button)
    }

    @Test
    fun `until OpenRouter says it, the row has no amount`() {
        section(InsightsSpent.Asked)

        words.takeLast(2) shouldBe listOf(Spent, AllCharged)
    }

    @Test
    fun `when OpenRouter does not say it, the row says so, without an amount`() {
        section(InsightsSpent.NotKnown)

        words.takeLast(2) shouldBe listOf(Spent, "OpenRouter couldn't answer")
    }

    @Test
    fun `without a key, there's no such row`() {
        section(InsightsSpent.NoKey)

        words.contains(Spent) shouldBe false
        words.contains("Model") shouldBe true
    }

    private fun section(spent: InsightsSpent, vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            Column {
                InsightsSection(
                    keyAdded = spent != InsightsSpent.NoKey,
                    model = "acme/fast-model",
                    spent = spent,
                    onChooseKey = {},
                    onChooseModel = {},
                )
            }
        }
    }

    private companion object {
        const val Spent = "Spent this month"
        const val AllCharged = "All this key was charged, as OpenRouter counts it"
    }
}
