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
import com.nivy.navigation.TransactionsScreen
import com.nivy.design.system.colors.GreenDark
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/** An account's page with a payment due and nothing yet in its month. */
@Composable
fun TransactionsUiTest(isDark: Boolean) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        NivyMaterial3Preview(isDark) {
            UI(
                period = TimePeriod(month = Month.monthsList().first(), year = 2023),
                baseCurrency = "BGN",
                currency = "BGN",

                categories = persistentListOf(),
                accounts = persistentListOf(),

                balance = 1314.578,
                balanceBaseCurrency = null,
                income = 8000.0,
                expenses = 6000.0,

                history = persistentListOf(),
                category = null,
                account = previewAccount("DSK", color = GreenDark, icon = "pet"),
                onSetPeriod = { },
                onPreviousMonth = {},
                onNextMonth = {},
                onDelete = {},
                onEditAccount = { _, _, _ -> },
                onEditCategory = {},
                upcoming = persistentListOf(
                    previewTransaction(
                        type = TransactionType.EXPENSE,
                        account = previewAccount("Cash", color = GreenDark, currency = "BGN", id = UUID(1L, 2L)),
                        amount = 10.0,
                    )
                ),
                updateAccountNameConfirmation = {},
                enableDeletionButton = true,
                deleteModal1Visible = false,
                onDeleteModal1Visible = {},
                skipAllModalVisible = false,
                onSkipAllModalVisible = {},
                onChoosePeriodModal = {},
                choosePeriodModal = null,
                screen = TransactionsScreen(),
                shouldShowAccountSpecificColorInTransactions = false
            )
        }
    }
}
