package com.nivy.wallet.utils

import androidx.compose.runtime.snapshots.Snapshot
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.TransactionType
import com.nivy.wallet.domain.data.NivyCurrency
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What each formatter writes while amounts are hidden, beside what it writes while they show. */
class AmountPrivacyTest {
    private val defaultLocale = Locale.getDefault()

    @Before
    fun usLocale() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `amounts show until they're hidden, and again once they're not`() {
        1_234.5.format("EUR") shouldBe "1,234.50"

        AmountPrivacy.hidden = true
        1_234.5.format("EUR") shouldBe "****"

        AmountPrivacy.hidden = false
        1_234.5.format("EUR") shouldBe "1,234.50"
    }

    @Test
    fun `a hidden amount is as long whatever it was, and keeps only its minus`() {
        // given
        val amounts = listOf(0.01, 7.0, 1_234.5, 9_876_543.21)

        // when
        AmountPrivacy.hidden = true

        // then
        for (amount in amounts) {
            withClue(amount) {
                amount.format("EUR") shouldBe "****"
                (-amount).format("EUR") shouldBe "-****"
                (-amount).format(NivyCurrency.fromCode("EUR")) shouldBe "-****"
            }
        }
    }

    @Test
    fun `zero has no minus while it's hidden, nor what shows as zero`() {
        AmountPrivacy.hidden = true

        listOf(0.0, -0.0, -0.004, 0.3 - (0.1 + 0.2)).map { it.format("EUR") } shouldBe List(4) { "****" }
        (-0.006).format("EUR") shouldBe "-****"
    }

    @Test
    fun `an amount of crypto is hidden too, with its minus down to its ninth decimal`() {
        listOf(0.5, -0.5, -0.0000000006, -0.0000000004).map { it.format("BTC") } shouldBe
            listOf("0.5", "-0.5", "-0.000000001", "0")

        AmountPrivacy.hidden = true

        listOf(0.5, -0.5, -0.0000000006, -0.0000000004).map { it.format("BTC") } shouldBe
            listOf("****", "-****", "-****", "****")
    }

    @Test
    fun `an amount keeps its code after it, on one line where it did`() {
        amountAndCode(-1_234.5, "EUR") shouldBe "-1,234.50 EUR"
        keptAmount(1_234.5, "EUR") shouldBe "1,234.50\u00A0EUR"

        AmountPrivacy.hidden = true

        formatAmount(1_234.5, "EUR") shouldBe "****"
        amountAndCode(1_234.5, "EUR") shouldBe "**** EUR"
        amountAndCode(-1_234.5, "EUR") shouldBe "-**** EUR"
        keptAmount(1_234.5, "EUR") shouldBe "****\u00A0EUR"
    }

    @Test
    fun `a cost is hidden as any amount is, also one too small to say`() {
        val costs = listOf(0.0, 0.0002, 0.0028, 0.12, 3.4)
        costs.map(::costInDollars) shouldBe
            listOf("0.00", "under\u00A00.001", "0.003", "0.12", "3.40").map { "$it\u00A0USD" }

        AmountPrivacy.hidden = true

        costs.map(::costInDollars) shouldBe List(costs.size) { "****\u00A0USD" }
    }

    @Test
    fun `a shortened amount doesn't tell its thousands or millions`() {
        val amounts = listOf(123_456.0, -123_456.0, 1_250_000.0, -1_250_000.0)
        amounts.map(::shortenAmount) shouldBe listOf("123.46k", "-123.46k", "1.25m", "-1.25m")
        amounts.map { formatAmount(it, "EUR", shorten = true) } shouldBe
            listOf("123.46k", "-123.46k", "1.25m", "-1.25m")

        AmountPrivacy.hidden = true

        amounts.map(::shortenAmount) shouldBe listOf("****", "-****", "****", "-****")
        amounts.map { formatAmount(it, "EUR", shorten = true) } shouldBe listOf("****", "-****", "****", "-****")
    }

    @Test
    fun `what's typed, saved or compared is never hidden`() {
        AmountPrivacy.hidden = true

        1_234.5.formatAlways("EUR") shouldBe "1,234.50"
        (-1_234.5).formatAlways(NivyCurrency.fromCode("EUR")) shouldBe "-1,234.50"
        (-0.004).formatAlways("EUR") shouldBe "0.00"
        0.000000001.formatAlways("BTC") shouldBe "0.000000001"
        shortenAlways(-123_456.0) shouldBe "-123.46k"
    }

    @Test
    fun `the keypad types and reads its digits while amounts are hidden`() {
        AmountPrivacy.hidden = true

        val typed = listOf("1", "2", "3", "4", ".", "5").fold("") { amount, key ->
            formatInputAmount(currency = "EUR", amount = amount, newSymbol = key) ?: amount
        }

        typed shouldBe "1,234.5"
        typed.amountToDoubleOrNull() shouldBe 1_234.5
        // The saved amount the keypad opens with is read back as it was.
        (-0.55).formatAlways("EUR").amountToDoubleOrNull() shouldBe -0.55
    }

    @Test
    fun `shares and counts stay as they are`() {
        AmountPrivacy.hidden = true

        12.34.formatDecimals(1) shouldBe "12.3"
        formatGainPercent(gain = 62.0, invested = 1_000.0) shouldBe "+6.2%"
        formatInt(12_345) shouldBe "12,345"
    }

    @Test
    fun `an amount is hidden while any of the groups it's worked out from is`() {
        // given: what each choice hides
        val hides = mapOf(
            setOf(BALANCES) to setOf(AmountKind.Balance, AmountKind.Invested, AmountKind.Mixed),
            setOf(INCOME) to setOf(AmountKind.Income, AmountKind.Flow, AmountKind.Mixed),
            setOf(SPENDING) to setOf(AmountKind.Spending, AmountKind.Flow, AmountKind.Invested, AmountKind.Mixed),
            setOf(BALANCES, INCOME) to AmountKind.entries.toSet() - AmountKind.Spending,
            setOf(BALANCES, SPENDING) to AmountKind.entries.toSet() - AmountKind.Income,
            setOf(INCOME, SPENDING) to AmountKind.entries.toSet() - AmountKind.Balance,
            AmountGroup.All to AmountKind.entries.toSet(),
        )

        hides.forEach { (groups, hidden) ->
            // when
            hide(groups)

            // then
            withClue(groups) {
                AmountKind.entries.filter { AmountPrivacy.hides(it) }.toSet() shouldBe hidden
                AmountKind.entries.filter { 1_234.5.format("EUR", it) == "****" }.toSet() shouldBe hidden
            }
        }
    }

    @Test
    fun `nothing hides while the switch is off, whatever it would hide`() {
        listOf(setOf(BALANCES), setOf(INCOME, SPENDING), AmountGroup.All).forEach { groups ->
            hide(groups)
            AmountPrivacy.hidden = false

            withClue(groups) {
                AmountKind.entries.filter { kind ->
                    AmountPrivacy.hides(kind) || AmountPrivacy.hidesHint(kind) || AmountPrivacy.hidesSign(kind) ||
                        AmountPrivacy.hidesBeside(kind, *AmountKind.entries.toTypedArray())
                } shouldBe emptyList()
            }
        }
    }

    @Test
    fun `what would tell an amount hides with it while others show, and stays with all of them hidden`() {
        // when: some
        hide(setOf(BALANCES))

        // then
        AmountKind.entries.filter { AmountPrivacy.hidesHint(it) } shouldBe
            listOf(AmountKind.Balance, AmountKind.Invested, AmountKind.Mixed)

        // when: all
        hide(AmountGroup.All)

        // then
        AmountKind.entries.filter { AmountPrivacy.hidesHint(it) } shouldBe emptyList()
    }

    @Test
    fun `a sign hides only where it's worked out from several groups, one of them hidden and one not`() {
        // given: an income's plus and an expense's minus only say what they are
        val hides = mapOf(
            setOf(BALANCES) to listOf(AmountKind.Invested, AmountKind.Mixed),
            setOf(INCOME) to listOf(AmountKind.Flow, AmountKind.Mixed),
            setOf(SPENDING) to listOf(AmountKind.Flow, AmountKind.Invested, AmountKind.Mixed),
            setOf(BALANCES, INCOME) to listOf(AmountKind.Flow, AmountKind.Invested, AmountKind.Mixed),
            AmountGroup.All to emptyList(),
        )

        hides.forEach { (groups, signs) ->
            // when
            hide(groups)

            // then
            withClue(groups) {
                AmountKind.entries.filter { AmountPrivacy.hidesSign(it) } shouldBe signs
                AmountKind.entries.filter { plusSign(5.0, it) == "" } shouldBe signs
                AmountKind.entries.filter { AmountPrivacy.hides(it) && (-5.0).format("EUR", it) == "****" } shouldBe
                    signs
            }
        }
    }

    @Test
    fun `a line hides beside one that shows, and stays beside others hidden with it`() {
        // when
        hide(setOf(INCOME))

        // then
        AmountPrivacy.hidesBeside(AmountKind.Income, AmountKind.Spending) shouldBe true
        AmountPrivacy.hidesBeside(AmountKind.Income, AmountKind.Flow, AmountKind.Spending) shouldBe true
        AmountPrivacy.hidesBeside(AmountKind.Spending, AmountKind.Income) shouldBe false
        AmountPrivacy.hidesBeside(AmountKind.Income, AmountKind.Flow) shouldBe false
        // Alone it has nothing to be measured against.
        AmountPrivacy.hidesBeside(AmountKind.Income) shouldBe false

        // when
        hide(AmountGroup.All)

        // then
        AmountPrivacy.hidesBeside(AmountKind.Income, AmountKind.Spending) shouldBe false
    }

    @Test
    fun `each formatter hides an amount by its kind, and one whose kind isn't said with any`() {
        // when
        hide(setOf(INCOME))

        // then
        amountAndCode(1_234.5, "EUR", AmountKind.Income) shouldBe "**** EUR"
        amountAndCode(1_234.5, "EUR", AmountKind.Spending) shouldBe "1,234.50 EUR"
        amountAndCode(1_234.5, "EUR") shouldBe "**** EUR"
        keptAmount(1_234.5, "EUR", AmountKind.Income) shouldBe "****\u00A0EUR"
        keptAmount(1_234.5, "EUR", AmountKind.Spending) shouldBe "1,234.50\u00A0EUR"
        keptAmount(1_234.5, "EUR") shouldBe "****\u00A0EUR"
        formatAmount(123_456.0, "EUR", shorten = true, AmountKind.Income) shouldBe "****"
        formatAmount(123_456.0, "EUR", shorten = true, AmountKind.Balance) shouldBe "123.46k"
        formatAmount(1_234.5, "EUR", kind = AmountKind.Balance) shouldBe "1,234.50"
        formatAmount(1_234.5, "EUR") shouldBe "****"
        shortenAmount(-123_456.0, AmountKind.Income) shouldBe "-****"
        shortenAmount(-123_456.0, AmountKind.Spending) shouldBe "-123.46k"
        shortenAmount(-123_456.0) shouldBe "****"
        1_234.5.format(NivyCurrency.fromCode("EUR"), AmountKind.Balance) shouldBe "1,234.50"
        costInDollars(0.0002) shouldBe "****\u00A0USD"
    }

    @Test
    fun `an amount worked out from several keeps its minus with all of them hidden, and loses it with some`() {
        // when
        hide(setOf(SPENDING))

        // then
        (-1_234.5).format("EUR", AmountKind.Flow) shouldBe "****"
        (-1_234.5).format("EUR", AmountKind.Spending) shouldBe "-****"
        (-1_234.5).masked(AmountKind.Flow) shouldBe "****"
        (-1_234.5).masked(AmountKind.Spending) shouldBe "-****"
        plusSign(1_234.5, AmountKind.Flow) shouldBe ""

        // when
        hide(AmountGroup.All)

        // then
        (-1_234.5).format("EUR", AmountKind.Flow) shouldBe "-****"
        (-1_234.5).masked(AmountKind.Flow) shouldBe "-****"
        plusSign(1_234.5, AmountKind.Flow) shouldBe "+"
    }

    @Test
    fun `what came in and went out comes to income or spending when there's only one of them`() {
        flowKind(income = 2_400.0, expenses = 0.0) shouldBe AmountKind.Income
        flowKind(income = 0.0, expenses = 80.0) shouldBe AmountKind.Spending
        flowKind(income = 2_400.0, expenses = 80.0) shouldBe AmountKind.Flow
        flowKind(AmountKind.Income, AmountKind.Spending) shouldBe AmountKind.Flow
        flowKind(AmountKind.Mixed, AmountKind.Spending) shouldBe AmountKind.Mixed
        flowKind(AmountKind.Income, AmountKind.Mixed) shouldBe AmountKind.Mixed
    }

    @Test
    fun `an amount with its sign, and one in dollars, hide by their kind`() {
        // when
        hide(setOf(INCOME))

        // then
        signedAmount(120.0, "EUR", AmountKind.Income) shouldBe "+****"
        signedAmount(-120.0, "EUR", AmountKind.Flow) shouldBe "****"
        signedAmount(-120.0, "EUR", AmountKind.Spending) shouldBe "-120.00"
        costInDollars(0.5, AmountKind.Spending) shouldBe "0.50\u00A0USD"
        costInDollars(0.5) shouldBe "****\u00A0USD"
    }

    @Test
    fun `only more than nothing has a plus`() {
        listOf(0.01, 0.0, -0.01).map { plusSign(it, AmountKind.Flow) } shouldBe listOf("+", "", "")
    }

    @Test
    fun `an income is income, and an expense or a transfer spending`() {
        TransactionType.entries.associateWith { it.amountKind } shouldBe mapOf(
            TransactionType.INCOME to AmountKind.Income,
            TransactionType.EXPENSE to AmountKind.Spending,
            TransactionType.TRANSFER to AmountKind.Spending,
        )
    }

    @Test
    fun `what writes an amount is told when amounts are hidden or written otherwise, so it's written again`() {
        // given: what a composition reads as it draws an amount
        fun readBy(write: () -> Unit): Int {
            val read = mutableSetOf<Any>()
            val snapshot = Snapshot.takeSnapshot(readObserver = read::add)
            snapshot.enter(write)
            snapshot.dispose()
            return read.size
        }

        // then: whether amounts are hidden, and the number format
        readBy { amountAndCode(1_234.5, "EUR") } shouldBe 2

        // when
        hide(setOf(BALANCES))

        // then: also which they are
        readBy { amountAndCode(1_234.5, "EUR", AmountKind.Income) } shouldBe 3
    }

    private fun hide(groups: Set<AmountGroup>) {
        AmountPrivacy.groups = groups
        AmountPrivacy.hidden = true
    }
}
