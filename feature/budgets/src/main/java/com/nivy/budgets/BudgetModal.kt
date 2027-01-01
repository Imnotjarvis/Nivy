package com.nivy.budgets

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalAmountSection
import com.nivy.wallet.ui.theme.modal.ModalDelete
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.retainState
import com.nivy.wallet.utils.AmountKind
import java.util.UUID
import androidx.compose.material3.MaterialTheme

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
    var nameTextFieldValue by retainState(shown) { selectEndTextFieldValue(initialBudget?.name?.value) }
    var amount by retainState(shown) { initialBudget?.amount?.value ?: 0.0 }
    // Without the ones deleted since, which older versions left in their budgets: they're not among
    // the ones to pick, so they couldn't be unpicked.
    var categoryIds by retainState(shown) {
        val there = shown?.categories.orEmpty().map { it.id }
        initialBudget?.categories.orEmpty().filter { it in there }
    }
    var accountIds by retainState(shown) {
        val there = shown?.accounts.orEmpty().map { it.id }
        initialBudget?.accounts.orEmpty().filter { it in there }
    }

    var amountModalVisible by retainState(shown) { false }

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
                    onDelete(initialBudget)
                    dismiss()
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

        PickSection(
            title = R.string.categories,
            none = R.string.budget_categories_none,
            some = R.string.budget_categories_picked,
            tag = "budget_categories_row",
            defaultIcon = R.drawable.ic_custom_category_s,
            items = remember(shown) { shown?.categories.orEmpty().map { Pick(it.id, it.name.value, it.icon?.id) } },
            picked = categoryIds,
        ) { categoryIds = it }

        Spacer(Modifier.height(24.dp))

        PickSection(
            title = R.string.accounts,
            none = R.string.budget_accounts_none,
            some = R.string.budget_accounts_picked,
            tag = "budget_accounts_row",
            defaultIcon = R.drawable.ic_custom_account_s,
            items = remember(shown) { shown?.accounts.orEmpty().map { Pick(it.id, it.name.value, it.icon?.id) } },
            picked = accountIds,
        ) { accountIds = it }

        Spacer(Modifier.height(24.dp))

        ModalAmountSection(
            label = stringResource(R.string.budget_amount),
            currency = shown?.baseCurrency ?: "",
            amount = amount,
            saved = initialBudget?.amount?.value,
            amountPaddingTop = 24.dp,
            amountPaddingBottom = 0.dp,
            kind = AmountKind.Spending,
        ) {
            amountModalVisible = true
        }
    }

    AmountModal(
        visible = amountModalVisible,
        title = stringResource(R.string.budget_amount),
        currency = shown?.baseCurrency ?: "",
        initialAmount = amount,
        dismiss = { amountModalVisible = false }
    ) {
        amount = it
    }
}

// A category or an account to pick.
private class Pick<Id>(val id: Id, val name: String, val icon: String?)

// A section to pick some of [items] in, or none of them: its title, and under it a grey line on what
// that means, at the dialog's edges, then the items, a tap picking one or taking it back.
@Composable
private fun <Id> PickSection(
    @StringRes title: Int,
    @StringRes none: Int,
    @StringRes some: Int,
    tag: String,
    @DrawableRes defaultIcon: Int,
    items: List<Pick<Id>>,
    picked: List<Id>,
    onPick: (List<Id>) -> Unit,
) {
    SectionTitle(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(title),
    )

    Spacer(Modifier.height(4.dp))

    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = if (picked.isEmpty()) stringResource(none) else stringResource(some, picked.size),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow(modifier = Modifier.testTag(tag)) {
        items.forEach { item ->
            ListItem(
                icon = item.icon,
                defaultIcon = defaultIcon,
                text = item.name,
                selected = item.id in picked,
            ) { selected ->
                onPick(if (selected) picked.filter { it != item.id } else picked + item.id)
            }
        }
    }
}
