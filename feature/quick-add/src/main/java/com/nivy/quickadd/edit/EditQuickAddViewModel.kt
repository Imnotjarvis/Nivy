package com.nivy.quickadd.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.TransactionType
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.QuickAddRepository
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.ui.edit.core.ItemForm
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormNeeds
import com.nivy.wallet.ui.edit.core.ItemFormState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject

/**
 * A quick add's editor, as a planned payment's without its schedule: its type, title, category,
 * account, or two for a transfer, the card it's paid with, and an amount, or none to enter each
 * time. All of that is the form they share ([ItemForm]).
 */
@Stable
@HiltViewModel
class EditQuickAddViewModel @Inject constructor(
    formNeeds: ItemFormNeeds,
    private val quickAddRepository: QuickAddRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
) : ComposeViewModel<ItemFormState, ItemFormEvent>() {

    private var orderNum = 0.0
    private val form = ItemForm(
        needs = formNeeds,
        scope = viewModelScope,
        item = ::quickAdd,
        saveItem = quickAddRepository::save,
        deleteItem = { deleteWithUndo.quickAdd(QuickAddId(it)) },
    )

    @Composable
    override fun uiState(): ItemFormState = form.state()

    override fun onEvent(event: ItemFormEvent) = form.onEvent(event)

    fun start(screen: EditQuickAddScreen) = form.start(screen) { all ->
        val saved = screen.quickAddId?.let { quickAddRepository.findById(QuickAddId(it)) }
        if (saved != null) {
            orderNum = saved.orderNum
            form.show(saved.id.value, saved.type, saved.title?.value, saved.amount?.value, saved.category?.value)
            form.accounts.show(all, saved.account, saved.toAccount, saved.creditCard)
        } else {
            // After the others.
            orderNum = (quickAddRepository.findAll().maxOfOrNull { it.orderNum } ?: -1.0) + 1.0
            form.show(UUID.randomUUID(), screen.type, screen.title, screen.amount, screen.categoryId)
            form.accounts.showNew(all, screen.type, screen.accountId, screen.toAccountId, screen.creditCardId)
        }
        saved != null
    }

    /** The quick add the form describes, or null while it's incomplete. */
    private fun quickAdd(): QuickAdd? = either {
        QuickAdd(
            id = QuickAddId(ensureNotNull(form.id) { "No quick add" }),
            type = form.type,
            account = ensureNotNull(form.accounts.account) { "No account" }.id,
            toAccount = form.accounts.toAccount?.id.takeIf { form.type == TransactionType.TRANSFER },
            // None: it's entered each time.
            amount = PositiveDouble.from(form.amount).getOrNull(),
            category = form.category?.id,
            title = form.title?.let(NotBlankTrimmedString::from)?.getOrNull(),
            creditCard = form.accounts.creditCard?.id,
            orderNum = orderNum,
        )
    }.getOrNull()
}
