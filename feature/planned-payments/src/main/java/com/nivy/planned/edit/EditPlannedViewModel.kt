package com.nivy.planned.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.navigation.EditPlannedScreen
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.ui.edit.core.ItemForm
import com.nivy.wallet.ui.edit.core.ItemFormNeeds
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

/** A planned payment's editor: the form it shares with a quick add's ([ItemForm]), and what only a plan has. */
@Stable
@HiltViewModel
class EditPlannedViewModel @Inject constructor(
    formNeeds: ItemFormNeeds,
    private val plannedPaymentRuleRepository: PlannedPaymentRuleRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val plannedPaymentsGenerator: PlannedPaymentsGenerator,
    private val transactionRepository: TransactionRepository,
    private val databaseTransaction: DatabaseTransaction,
    private val timeConverter: TimeConverter,
) : ComposeViewModel<EditPlannedScreenState, EditPlannedScreenEvent>() {

    private var description by mutableStateOf<String?>(null)
    private var startDate by mutableStateOf<LocalDateTime?>(null)
    private var intervalN by mutableStateOf<Int?>(null)
    private var intervalType by mutableStateOf<IntervalType?>(null)
    private var oneTime by mutableStateOf(false)
    private var endDate by mutableStateOf<LocalDateTime?>(null)
    private var automatic by mutableStateOf(false)

    // The saved transaction a new rule repeats: it's the rule's first payment.
    private var repeatedTransaction: TransactionId? = null
    private var lastSaved: PlannedPaymentRule? = null

    private val form = ItemForm(
        needs = formNeeds,
        scope = viewModelScope,
        item = ::rule,
        saveItem = ::save,
        deleteItem = { deleteWithUndo.plannedPayment(PlannedPaymentRuleId(it)) },
    )

    @Composable
    override fun uiState() = EditPlannedScreenState(
        form = form.state(),
        description = description,
        startDate = startDate,
        intervalN = intervalN,
        intervalType = intervalType,
        oneTime = oneTime,
        endDate = endDate,
        automatic = automatic,
    )

    override fun onEvent(event: EditPlannedScreenEvent) = when (event) {
        is EditPlannedScreenEvent.OnForm -> form.onEvent(event.event)
        is EditPlannedScreenEvent.OnRuleChanged -> form.change {
            startDate = event.schedule.startDate
            intervalN = event.schedule.intervalN
            intervalType = event.schedule.intervalType
            oneTime = event.schedule.oneTime
            endDate = event.schedule.endDate
        }
        is EditPlannedScreenEvent.OnDescriptionChanged -> form.change { description = event.newDescription }
        is EditPlannedScreenEvent.OnAutomaticChanged -> form.change { automatic = event.automatic }
    }

    fun start(screen: EditPlannedScreen) = form.start(screen) { all ->
        repeatedTransaction = screen.repeatedTransactionId?.let(::TransactionId)
        val rule = screen.plannedPaymentRuleId?.let {
            plannedPaymentRuleRepository.findById(PlannedPaymentRuleId(it))
        }
        if (rule != null) display(rule, all) else displayNew(screen, all)
        screen.plannedPaymentRuleId != null
    }

    private fun display(rule: PlannedPaymentRule, all: List<Account>) {
        form.show(rule.id.value, rule.type, rule.title?.value, rule.amount.value, rule.category?.value)
        form.accounts.show(all, rule.account, rule.toAccount, rule.creditCard)
        description = rule.description?.value
        startDate = with(timeConverter) { rule.startDate.toLocalDateTime() }
        oneTime = rule.interval == null
        intervalN = rule.interval?.n?.value
        intervalType = rule.interval?.type
        endDate = rule.endDate?.let { with(timeConverter) { it.toLocalDateTime() } }
        automatic = rule.automatic
    }

    private fun displayNew(screen: EditPlannedScreen, all: List<Account>) {
        form.show(UUID.randomUUID(), screen.type, screen.title, screen.amount, screen.categoryId)
        form.accounts.showNew(all, screen.type, screen.accountId, screen.toAccountId, screen.creditCardId)
        description = screen.description
        // The day the schedule dialog starts on, today without one: it has no schedule yet.
        startDate = screen.startDate?.let { with(timeConverter) { it.toLocalDateTime() } }
        oneTime = false
        intervalN = null
        intervalType = null
        endDate = null
        automatic = false
    }

    // Generating deletes the unpaid payments and adds them again: the form saves one at a time, in order,
    // or overlapping runs would leave duplicates.
    private suspend fun save(rule: PlannedPaymentRule) {
        // The rule as it was, so that the payments already skipped stay so, and what was
        // changed on one by hand; one with nothing left to pay ended with its last save.
        val previous = plannedPaymentRuleRepository.findById(rule.id)
            ?: lastSaved?.takeIf { it.id == rule.id }
        // The form doesn't have the last date it planned.
        val saving = rule.copy(plannedUntil = previous?.plannedUntil)
        // One database transaction: a payment that isn't as the rule has it was changed by hand.
        lastSaved = databaseTransaction.run {
            plannedPaymentRuleRepository.save(saving)
            repeatedTransaction?.let { transactionRepository.findById(it) }
                ?.let { transactionRepository.save(it.firstPaymentOf(rule)) }
            plannedPaymentsGenerator.generate(saving, previous = previous)
        }
    }

    /** The rule the form describes, or null while it's incomplete. */
    private fun rule(): PlannedPaymentRule? = either {
        val startDate = ensureNotNull(startDate) { "No start date" }
        PlannedPaymentRule(
            id = PlannedPaymentRuleId(ensureNotNull(form.id) { "No rule" }),
            type = form.type,
            account = ensureNotNull(form.accounts.account) { "No account" }.id,
            toAccount = form.accounts.toAccount?.id.takeIf { form.type == TransactionType.TRANSFER },
            amount = PositiveDouble.from(form.amount).bind(),
            category = form.category?.id,
            title = form.title?.let(NotBlankTrimmedString::from)?.getOrNull(),
            description = description?.let(NotBlankTrimmedString::from)?.getOrNull(),
            startDate = with(timeConverter) { startDate.toUTC() },
            interval = if (oneTime) {
                null
            } else {
                PlannedPaymentInterval(
                    n = PositiveInt.from(ensureNotNull(intervalN) { "No interval" }).bind(),
                    type = ensureNotNull(intervalType) { "No interval type" },
                )
            },
            endDate = endDate.takeUnless { oneTime }?.let { with(timeConverter) { it.toUTC() } },
            creditCard = form.accounts.creditCard?.id,
            automatic = automatic,
        )
    }.getOrNull()

    /**
     * This paid transaction as [rule]'s first payment: in the rule, paid for the day it was made,
     * its purchase's for one paid with a card.
     */
    private fun Transaction.firstPaymentOf(rule: PlannedPaymentRule): Transaction {
        val metadata = metadata.copy(
            recurringRuleId = rule.id.value,
            paidForDateTime = metadata.purchaseDateTime ?: time,
        )
        return copy(metadata = metadata)
    }
}
