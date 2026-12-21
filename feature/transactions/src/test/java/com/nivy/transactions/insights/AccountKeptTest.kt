package com.nivy.transactions.insights

import com.nivy.base.model.TransactionType
import com.nivy.transactions.DaysAhead
import com.nivy.transactions.DueOut
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NamedPayment
import com.nivy.transactions.OverdueIn
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.wallet.ui.insights.ScreenPanel
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.YearMonth

/**
 * The JSON an answer keeps of each panel the account page lends it, typed out: a name that changed would
 * leave the answers already kept without their panel.
 */
class AccountKeptTest {
    @Test
    fun `an account's next days are kept as this, and so a kept answer still draws`() =
        AccountScreenPanels.NextDays.keeps(
            shown = NextDaysShown(
                account = "Main Bank",
                days = DaysAhead(
                    currency = "EUR",
                    today = dec(9),
                    closes = listOf(5.0, -335.0) + List(28) { -400.0 },
                    marked = listOf(0, 1, 2),
                    noted = 1,
                    lowest = 2,
                    need = 400.0,
                    due = DueOut(NamedPayment(TransactionType.EXPENSE, 340.0, "Visa"), others = 1, card = true),
                    overdueIn = OverdueIn(count = 1, only = NamedPayment(TransactionType.INCOME, 60.0)),
                ),
            ),
            serializer = NextDaysShown.serializer(),
            json = """
                {
                  "account": "Main Bank",
                  "days": {
                    "currency": "EUR",
                    "today": "2026-12-09",
                    "closes": [5.0, -335.0, ${closes(-400.0, days = 28)}],
                    "marked": [0, 1, 2],
                    "noted": 1,
                    "lowest": 2,
                    "need": 400.0,
                    "due": {
                      "payment": {"type": "EXPENSE", "amount": 340.0, "title": "Visa"},
                      "others": 1,
                      "card": true
                    },
                    "overdueIn": {"count": 1, "only": {"type": "INCOME", "amount": 60.0}}
                  }
                }
            """,
        )

    @Test
    fun `an investment's value is kept as this, and so a kept answer still draws`() =
        AccountScreenPanels.AccountValue.keeps(
            shown = AccountValueShown(
                account = "Broker",
                currency = "EUR",
                months = listOf(
                    MonthValue(YearMonth.of(2026, 10), value = 7_350.0, invested = 7_000.0),
                    MonthValue(YearMonth.of(2026, 11), value = 7_820.0, invested = 7_000.0),
                ),
                now = 7_820.0,
                putIn = 7_000.0,
            ),
            serializer = AccountValueShown.serializer(),
            json = """
                {
                  "account": "Broker",
                  "currency": "EUR",
                  "months": [
                    {"month": "2026-10", "value": 7350.0, "invested": 7000.0},
                    {"month": "2026-11", "value": 7820.0, "invested": 7000.0}
                  ],
                  "now": 7820.0,
                  "putIn": 7000.0
                }
            """,
        )

    @Test
    fun `what can't be drawn isn't, days without a close, notes on none of them, or a line of one month`() {
        // given: Main Bank's days, as few or as many as said, their notes telling of one
        fun days(closes: Int, noted: Int) = """
            {
              "account": "Main Bank",
              "days": {
                "currency": "EUR",
                "today": "2026-12-09",
                "closes": [${closes(50.0, days = closes)}],
                "marked": [],
                "noted": $noted,
                "lowest": 0
              }
            }
        """

        // then
        AccountScreenPanels.NextDays.draws(days(closes = 30, noted = 0)) shouldBe true
        AccountScreenPanels.NextDays.draws(days(closes = 7, noted = 0)) shouldBe false
        AccountScreenPanels.NextDays.draws(days(closes = 30, noted = 30)) shouldBe false
        AccountScreenPanels.AccountValue.draws(
            """
                {
                  "account": "Broker",
                  "currency": "EUR",
                  "months": [{"month": "2026-11", "value": 7820.0, "invested": 7000.0}],
                  "now": 7820.0,
                  "putIn": 7000.0
                }
            """
        ) shouldBe false
    }

    // The same [close] on so many [days], as JSON writes them.
    private fun closes(close: Double, days: Int): String = List(days) { close }.joinToString()

    private fun ScreenPanel<*>.draws(json: String): Boolean = drawing(Json.parseToJsonElement(json)) != null

    // [shown] is kept as [json], which this panel draws.
    private fun <T : Any> ScreenPanel<T>.keeps(shown: T, serializer: KSerializer<T>, json: String) {
        val kept = Json.parseToJsonElement(json)
        Json.encodeToJsonElement(serializer, shown) shouldBe kept
        drawing(kept).shouldNotBeNull()
    }
}
