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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.loans.LoanModal
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.navigation.LoanDetailsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.MainActionBar
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.ReorderModal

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
 * The loans list, with Add loan at its foot.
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
        onBack = { nav.back() },
        onOpen = { item: DisplayLoan ->
            nav.navigateTo(screen = LoanDetailsScreen(loanId = item.loan.id.value))
        },
        onReorder = { onEventHandler.invoke(LoanScreenEvent.OnReOrderModalShow(show = true)) },
    )

    MainActionBar {
        NivyButton(text = stringResource(R.string.add_loan), iconStart = R.drawable.ic_plus) {
            onEventHandler.invoke(LoanScreenEvent.OnAddLoan)
        }
    }

    ReorderModal(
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
