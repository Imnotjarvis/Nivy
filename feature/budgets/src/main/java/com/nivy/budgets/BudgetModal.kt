package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.ui.theme.components.ListItemFlowRow
import com.nivy.wallet.ui.theme.modal.ModalNameInput
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalAmountSection
import com.nivy.wallet.ui.theme.modal.ModalDelete
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import java.util.UUID
import androidx.compose.material3.MaterialTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

data class BudgetModalData(
    val budget: Budget?,

    val baseCurrency: String,
    val categories: List<Category>,
    val accounts: List<Account>,

    val id: UUID = UUID.randomUUID(),
    val autoFocusKeyboard: Boolean = true,
)

@Composable
internal fun BoxWithConstraintsScope.BudgetModal(
    modal: BudgetModalData?,

    onCreate: (
        name: NotBlankTrimmedString,
        amount: PositiveDouble,
        categories: List<CategoryId>,
        accounts: List<AccountId>,
    ) -> Unit,
    onEdit: (Budget) -> Unit,
    onDelete: (Budget) -> Unit,
    dismiss: () -> Unit
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    val initialBudget = shown?.budget
    var nameTextFieldValue by remember(shown) {
        mutableStateOf(selectEndTextFieldValue(initialBudget?.name?.value))
    }
    var amount by remember(shown) {
        mutableDoubleStateOf(initialBudget?.amount?.value ?: 0.0)
    }
    // Without the ones deleted since, which older versions left in their budgets: they're not among
    // the ones to pick, so they couldn't be unpicked.
    var categoryIds by remember(shown) {
        val there = shown?.categories.orEmpty().map { it.id }
        mutableStateOf(initialBudget?.categories.orEmpty().filter { it in there })
    }
    var accountIds by remember(shown) {
        val there = shown?.accounts.orEmpty().map { it.id }
        mutableStateOf(initialBudget?.accounts.orEmpty().filter { it in there })
    }

    var amountModalVisible by remember(shown) { mutableStateOf(false) }
    var deleteModalVisible by remember(shown) { mutableStateOf(false) }

    NivyModal(
        visible = modal != null,
        dismiss = dismiss,
        primaryAction = {
            val name = NotBlankTrimmedString.from(nameTextFieldValue.text).getOrNull()
            val positiveAmount = PositiveDouble.from(amount).getOrNull()
            ModalAddSave(
                item = shown?.budget,
                enabled = name != null && positiveAmount != null
            ) {
                if (name == null || positiveAmount == null) return@ModalAddSave
                if (initialBudget != null) {
                    onEdit(
                        initialBudget.copy(
                            name = name,
                            amount = positiveAmount,
                            categories = categoryIds,
                            accounts = accountIds,
                        )
                    )
                } else {
                    onCreate(name, positiveAmount, categoryIds, accountIds)
                }

                dismiss()
            }
        }
    ) {
        Spacer(Modifier.height(32.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModalTitle(
                text = if (shown?.budget != null) {
                    stringResource(
                        R.string.edit_budget
                    )
                } else {
                    stringResource(R.string.create_budget)
                }
            )

            if (initialBudget != null) {
                Spacer(Modifier.weight(1f))

                ModalDelete {
                    deleteModalVisible = true
                }

                Spacer(Modifier.width(24.dp))
            }
        }

        Spacer(Modifier.height(24.dp))

        ModalNameInput(
            hint = stringResource(R.string.budget_name),
            autoFocusKeyboard = shown?.autoFocusKeyboard ?: true,
            textFieldValue = nameTextFieldValue,
            setTextFieldValue = {
                nameTextFieldValue = it
            }
        )

        Spacer(Modifier.height(24.dp))

        CategoriesRow(
            categories = shown?.categories ?: emptyList(),
            budgetCategoryIds = categoryIds.toImmutableList(),
            onSetBudgetCategoryIds = {
                categoryIds = it
            }
        )

        Spacer(Modifier.height(24.dp))

        AccountsRow(
            accounts = shown?.accounts ?: emptyList(),
            budgetAccountIds = accountIds.toImmutableList(),
            onSetBudgetAccountIds = {
                accountIds = it
            }
        )

        Spacer(Modifier.height(24.dp))

        ModalAmountSection(
            label = stringResource(R.string.budget_amount_uppercase),
            currency = shown?.baseCurrency ?: "",
            amount = amount,
            saved = initialBudget?.amount?.value,
            amountPaddingTop = 24.dp,
            amountPaddingBottom = 0.dp
        ) {
            amountModalVisible = true
        }
    }

    val amountModalId = remember(shown, amount) {
        UUID.randomUUID()
    }
    AmountModal(
        id = amountModalId,
        visible = amountModalVisible,
        title = stringResource(R.string.budget_amount_uppercase),
        currency = shown?.baseCurrency ?: "",
        initialAmount = amount,
        dismiss = { amountModalVisible = false }
    ) {
        amount = it
    }

    DeleteModal(
        visible = deleteModalVisible,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(
            R.string.confirm_budget_deletion_warning,
            nameTextFieldValue.text
        ),
        dismiss = { deleteModalVisible = false }
    ) {
        if (initialBudget != null) {
            onDelete(initialBudget)
        }
        deleteModalVisible = false
        dismiss()
    }
}

// A section's title, and under it a grey line on what its choice means, at the dialog's edges.
@Composable
private fun SectionHeading(title: String, context: String) {
    SectionTitle(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = title,
    )

    Spacer(Modifier.height(4.dp))

    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = context,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
    )
}

@Composable
private fun CategoriesRow(
    categories: List<Category>,
    budgetCategoryIds: ImmutableList<CategoryId>,

    onSetBudgetCategoryIds: (List<CategoryId>) -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.categories),
        context = if (budgetCategoryIds.isEmpty()) {
            stringResource(R.string.budget_categories_none)
        } else {
            stringResource(R.string.budget_categories_picked, budgetCategoryIds.size)
        },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow(modifier = Modifier.testTag("budget_categories_row")) {
        categories.forEach { category ->
            ListItem(
                icon = category.icon?.id,
                defaultIcon = R.drawable.ic_custom_category_s,
                text = category.name.value,
                selected = budgetCategoryIds.contains(category.id)
            ) { selected ->
                if (selected) {
                    // remove category
                    onSetBudgetCategoryIds(budgetCategoryIds.filter { it != category.id })
                } else {
                    // add category
                    onSetBudgetCategoryIds(budgetCategoryIds.plus(category.id))
                }
            }
        }
    }
}

@Composable
private fun AccountsRow(
    accounts: List<Account>,
    budgetAccountIds: ImmutableList<AccountId>,

    onSetBudgetAccountIds: (List<AccountId>) -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.accounts),
        context = if (budgetAccountIds.isEmpty()) {
            stringResource(R.string.budget_accounts_none)
        } else {
            stringResource(R.string.budget_accounts_picked, budgetAccountIds.size)
        },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow(modifier = Modifier.testTag("budget_accounts_row")) {
        accounts.forEach { account ->
            ListItem(
                icon = account.icon?.id,
                defaultIcon = R.drawable.ic_custom_account_s,
                text = account.name.value,
                selected = budgetAccountIds.contains(account.id)
            ) { selected ->
                if (selected) {
                    onSetBudgetAccountIds(budgetAccountIds.filter { it != account.id })
                } else {
                    onSetBudgetAccountIds(budgetAccountIds.plus(account.id))
                }
            }
        }
    }
}
