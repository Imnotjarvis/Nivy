package com.nivy.transactions

import androidx.compose.runtime.Composable
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.design.system.colors.GreenDark
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/** An account's page with a payment due and nothing yet in its month. */
@Composable
fun TransactionsUiTest(isDark: Boolean) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        NivyMaterial3Preview(isDark) {
            SamplePage(
                PageSample.State.copy(
                    period = January,
                    content = PageSample.Content.copy(
                        period = January,
                        baseCurrency = "BGN",
                        currency = "BGN",
                        accounts = persistentListOf(),
                        account = previewAccount("DSK", color = GreenDark, icon = "pet"),
                        balance = 1314.578,
                        income = 8000.0,
                        expenses = 6000.0,
                        history = persistentListOf(),
                        upcoming = Due(
                            persistentListOf(
                                previewTransaction(
                                    type = TransactionType.EXPENSE,
                                    account = Cash,
                                    amount = 10.0,
                                    // The same payment each time this is composed: another one would fade in.
                                    id = UUID(3L, 4L),
                                )
                            )
                        ),
                        chart = null,
                    ),
                )
            )
        }
    }
}

private val Cash = previewAccount("Cash", color = GreenDark, currency = "BGN", id = UUID(1L, 2L))
private val January = TimePeriod(month = Month.monthsList().first(), year = 2023)
