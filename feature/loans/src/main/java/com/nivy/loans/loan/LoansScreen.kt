package com.nivy.loans.loan

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.base.model.LoanType
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Blue
import com.nivy.loans.LoanModal
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.navigation.LoanDetailsScreen
import com.nivy.navigation.navigation
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewLoan
import com.nivy.wallet.ui.theme.components.ReorderModalSingleType
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDateTime

@Composable
fun BoxWithConstraintsScope.LoansScreen() {
    val viewModel: LoanViewModel = viewModel()
    val state = viewModel.uiState()
    UI(
        state = state,
        onEventHandler = viewModel::onEvent
    )
}

/**
 * The loans list, with the bar under it: back, and Add loan.
 * @param paidBackUnfolded whether the loans paid back start unfolded.
 */
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: LoanScreenState,
    onEventHandler: (LoanScreenEvent) -> Unit = {},
    paidBackUnfolded: Boolean = false,
) {
    val nav = navigation()
    // Where the fold is, kept as the page is left and come back to.
    var unfolded by rememberSaveable { mutableStateOf(paidBackUnfolded) }
    LoansOneList(
        state = state,
        paidBackUnfolded = unfolded,
        setPaidBackUnfolded = { unfolded = it },
        onOpen = { item: DisplayLoan ->
            nav.navigateTo(screen = LoanDetailsScreen(loanId = item.loan.id.value))
        },
        onReorder = { onEventHandler.invoke(LoanScreenEvent.OnReOrderModalShow(show = true)) },
    )

    LoanBottomBar(
        onBack = { nav.back() },
        onAdd = { onEventHandler.invoke(LoanScreenEvent.OnAddLoan) }
    )

    ReorderModalSingleType(
        visible = state.reorderModalVisible,
        // Only the open loans are in an order of their own.
        initialItems = state.pendingLoans,
        dismiss = {
            onEventHandler.invoke(LoanScreenEvent.OnReOrderModalShow(show = false))
        },
        onReordered = {
            onEventHandler.invoke(LoanScreenEvent.OnReordered(reorderedList = it))
        }
    ) { _, item ->
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 24.dp)
                .padding(vertical = 8.dp),
            text = item.loan.name.value,
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )
    }

    if (state.loanModalData != null) {
        LoanModal(
            accounts = state.accounts,
            onCreateAccount = {
                onEventHandler.invoke(LoanScreenEvent.OnCreateAccount(accountData = it))
            },
            modal = state.loanModalData,
            onCreateLoan = {
                onEventHandler.invoke(LoanScreenEvent.OnLoanCreate(createLoanData = it))
            },
            onEditLoan = { _, _ -> },
            dismiss = {
                onEventHandler.invoke(LoanScreenEvent.OnLoanModalDismiss)
            },
            dateTime = state.dateTime,
            onSetDate = {
                onEventHandler.invoke(LoanScreenEvent.OnChangeDate)
            },
            onSetTime = {
                onEventHandler.invoke(LoanScreenEvent.OnChangeTime)
            }
        )
    }
}

/** For Preview purpose **/
private val testDateTime = LocalDateTime.of(2023, 4, 20, 0, 35)

@Preview
@Composable
private fun Preview(theme: Theme = Theme.LIGHT) {
    NivyPreview(theme) {
        UI(state = sampleLoanScreenState())
    }
}

/**
 * A loan lent and still open, and one paid back, as the screenshots show them. Its colors are the
 * theme's at the call.
 */
internal fun sampleLoanScreenState() = LoanScreenState(
    completedLoans = persistentListOf(
        DisplayLoan(
            loan = previewLoan(
                name = "Loan 2",
                amount = 7000.0,
                color = Blue,
                type = LoanType.LEND,
                dateTime = testDateTime,
                icon = "bank",
            ),
            loanTotalAmount = 7000.0,
            amountPaid = 7000.0,
            currencyCode = "INR",
            percentPaid = 1.0,
            paidOff = true,
        ),
    ),
    pendingLoans = persistentListOf(
        DisplayLoan(
            loan = previewLoan(
                name = "Loan 3",
                amount = 7000.0,
                color = Blue,
                type = LoanType.LEND,
                dateTime = testDateTime,
                icon = "bank",
            ),
            loanTotalAmount = 7000.0,
            amountPaid = 5600.0,
            currencyCode = "INR",
            percentPaid = 0.8
        ),
    ),
    accounts = persistentListOf(),
    baseCurrency = "INR",
    totalOwe = 0.0,
    totalOwed = 1400.0,
    oweCount = 0,
    owedCount = 1,
    loanModalData = null,
    reorderModalVisible = false,
    dateTime = Instant.now()
)

/** For screenshot testing */
@Composable
fun LoanScreenUiTest(isDark: Boolean) {
    val theme = when (isDark) {
        true -> Theme.DARK
        false -> Theme.LIGHT
    }
    Preview(theme)
}
