package com.nivy.ui.testing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AmountGroup
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAmount
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The amounts [HiddenAmountsTest] finds on a page that should have hidden them, and what it leaves alone. */
class AmountsLeftOnPageTest : HiddenAmountsTest() {
    @Test
    fun `a page that hides all its amounts has none left`() {
        amountsLeftOn {
            Column {
                Text(amountAndCode(-1_234.5, "EUR"))
                Text("${formatAmount(123_456.0, "EUR", shorten = true)} EUR spent, 12.5% of it on Nov 30")
            }
        } shouldBe emptySet()
    }

    @Test
    fun `an amount written without the app's formatters is found, wherever it's said`() {
        amountsLeftOn {
            Column {
                Text("Spent ${"%.2f".format(1_234.5)}\u00A0EUR in all")
                Box(Modifier.semantics { contentDescription = "Income this month, 3,045.00 USD" })
                Box(Modifier.semantics { stateDescription = "450 EUR a month" })
                Text(amountAndCode(80.0, "EUR"))
            }
        } shouldBe setOf("Spent 1234.50 EUR in all", "Income this month, 3,045.00 USD", "450 EUR a month")
    }

    @Test
    fun `an amount kept from before it was hidden is found`() {
        amountsLeftOn {
            val kept = remember { amountAndCode(80.0, "EUR") }
            Text(kept)
        } shouldBe setOf("80.00 EUR")
    }

    @Test
    fun `an amount far below the first screen is found`() {
        amountsLeftOn {
            LazyColumn {
                items(30) { Box(Modifier.height(100.dp)) { Text("Row ${it + 1}") } }
                item { Text("12.50") }
            }
        } shouldBe setOf("12.50")
    }

    @Test
    fun `an amount on a sheet the page opens is found, also once it's closed`() {
        amountsLeftOn(tap("Filter"), tap("Close")) { PageWithSheet() } shouldBe setOf("At least 50.00 EUR")
    }

    @Test
    fun `with only some amounts hidden, the others are left`() {
        // given
        val page = @Composable {
            Column {
                Text(amountAndCode(2_500.0, "EUR", AmountKind.Balance))
                Text(amountAndCode(1_800.0, "EUR", AmountKind.Income))
                Text(amountAndCode(-45.0, "EUR", AmountKind.Spending))
                Text(amountAndCode(80.0, "EUR"))
            }
        }

        // then
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES), page = page) shouldBe setOf("1,800.00 EUR", "-45.00 EUR")
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES, AmountGroup.SPENDING), page = page) shouldBe
            setOf("1,800.00 EUR")
        amountsLeftOn(page = page) shouldBe emptySet()
    }

    @Test
    fun `a percentage is left only where it's asked for, but for one that may stay`() {
        // given
        val page = @Composable {
            Column {
                Text(amountAndCode(80.0, "EUR"))
                Text("+6.2% return")
                Text("12.5\u00A0% of it")
                Text("3 of 5 months")
            }
        }

        // then
        amountsLeftOn(page = page) shouldBe emptySet()
        amountsLeftOn(shares = true, page = page) shouldBe setOf("+6.2% return", "12.5 % of it")
        amountsLeftOn(mayStay = setOf("6.2%"), shares = true, page = page) shouldBe setOf("12.5 % of it")
    }

    @Test
    fun `an amount that may stay is left out, and no other in the same text`() {
        val mayStay = setOf("under 15 EUR")

        amountsLeftOn(mayStay = mayStay) { Text("3 purchases under 15\u00A0EUR") } shouldBe emptySet()
        amountsIn(listOf("41.20 EUR on purchases under 15 EUR"), mayStay) shouldBe
            listOf("41.20 EUR on purchases under 15 EUR")
        amountsIn(listOf("1,215 EUR"), mayStay = setOf("15 EUR")) shouldBe listOf("1,215 EUR")
    }

    @Test
    fun `amounts show again after it, also when the page can't be drawn`() {
        amountsLeftOn { Text("Hidden: ${AmountPrivacy.hidden}") }
        AmountPrivacy.hidden shouldBe false

        shouldThrow<IllegalStateException> {
            amountsLeftOn(tap("Filter"), hiding = setOf(AmountGroup.INCOME)) { error("No page") }
        }
        AmountPrivacy.hidden shouldBe false
        AmountPrivacy.groups shouldBe AmountGroup.All
    }

    @Test
    fun `a page that says nothing isn't taken for one without amounts`() {
        shouldThrow<IllegalStateException> { amountsLeftOn { Box(Modifier.fillMaxSize()) } }
    }

    @Test
    fun `what looks like money is, and nothing else`() {
        listOf(
            "8,450 EUR", "-12.50 EUR", "123.46k USD", "0.5 BTC", "EUR 20", "12.50", "+1,234.50", "7.00 a day",
            "123.46k", "about 1.25m", "100k", "Of 400.00 EUR, 12.5%",
        ).forEach { withClue(it) { amountsIn(listOf(it)) shouldBe listOf(it) } }
        listOf(
            "****", "-**** EUR", "**** EUR left", "12.50%", "12.50 %", "+6.2%", "Nov 30, 2027", "30.11.2027", "18:05",
            "3 of 5 months", "1,234 transactions", "5-15", "What EUR buys", "20 Euros Street", "2km", "",
        ).forEach { withClue(it) { amountsIn(listOf(it)) shouldBe emptyList() } }
    }

    @Test
    fun `a whole number is an amount when the text after it is its code`() {
        amountsIn(listOf("Balance", "8,450", "EUR")) shouldBe listOf("8,450 EUR")
        amountsIn(listOf("Balance", "****", "EUR", "3", "accounts")) shouldBe emptyList()
    }

    @Composable
    private fun PageWithSheet() {
        var open by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize()) {
            Text("Filter", Modifier.clickable { open = true })
            if (open) {
                Column {
                    Text("At least 50.00 EUR")
                    Text("Close", Modifier.clickable { open = false })
                }
            }
        }
    }
}
