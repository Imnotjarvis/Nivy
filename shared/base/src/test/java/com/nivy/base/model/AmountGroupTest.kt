package com.nivy.base.model

import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The groups of amounts to hide are kept by name: names read back are their groups, and never none of them. */
class AmountGroupTest {
    @Test
    fun `any choice of groups is read back from the names it's kept under`() {
        val choices = listOf(
            setOf(BALANCES),
            setOf(INCOME),
            setOf(SPENDING),
            setOf(BALANCES, INCOME),
            setOf(BALANCES, SPENDING),
            setOf(INCOME, SPENDING),
            AmountGroup.All,
        )

        for (choice in choices) {
            withClue(choice) { AmountGroup.stored(choice.map { it.name }) shouldBe choice }
        }
    }

    @Test
    fun `a name that isn't a group's is left out, and the others are read`() {
        AmountGroup.stored(listOf("SAVINGS", "INCOME", "")) shouldBe setOf(INCOME)
    }

    @Test
    fun `no names, or none that's a group's, is no choice`() {
        AmountGroup.stored(null) shouldBe null
        AmountGroup.stored(emptySet()) shouldBe null
        AmountGroup.stored(listOf("", "income", "SAVINGS")) shouldBe null
    }

    @Test
    fun `all of them are the three there are`() {
        AmountGroup.All shouldBe setOf(BALANCES, INCOME, SPENDING)
    }
}
