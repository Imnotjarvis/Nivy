package com.nivy.planned.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.wallet.ui.component.transaction.SectionDivider
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.appearTween
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.absoluteValue
import androidx.compose.material3.MaterialTheme

@Suppress("LongParameterList")
@Composable
internal fun PlannedPaymentsLazyColumn(
    header: @Composable () -> Unit,
    currency: String,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    oneTime: ImmutableList<PlannedPaymentRule>,
    oneTimeIncome: Double,
    oneTimeExpenses: Double,
    recurring: ImmutableList<PlannedPaymentRule>,
    recurringIncome: Double,
    recurringExpenses: Double,
    oneTimeExpanded: Boolean,
    recurringExpanded: Boolean,
    setOneTimeExpanded: (Boolean) -> Unit,
    setRecurringExpanded: (Boolean) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val nav = navigation()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        state = listState
    ) {
        item(key = "header") {
            Animated {
                header()
            }
        }

        plannedPaymentItems(
            nav = nav,
            currency = currency,
            categories = categories,
            accounts = accounts,

            oneTime = oneTime,
            oneTimeIncome = oneTimeIncome,
            oneTimeExpenses = oneTimeExpenses,
            oneTimeExpanded = oneTimeExpanded,
            setOneTimeExpanded = setOneTimeExpanded,

            recurring = recurring,
            recurringIncome = recurringIncome,
            recurringExpenses = recurringExpenses,
            recurringExpanded = recurringExpanded,
            setRecurringExpanded = setRecurringExpanded
        )
    }
}

@Suppress("LongParameterList")
private fun LazyListScope.plannedPaymentItems(
    nav: Navigation,
    currency: String,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,

    oneTime: ImmutableList<PlannedPaymentRule>,
    oneTimeIncome: Double,
    oneTimeExpenses: Double,
    oneTimeExpanded: Boolean,
    setOneTimeExpanded: (Boolean) -> Unit,

    recurring: ImmutableList<PlannedPaymentRule>,
    recurringIncome: Double,
    recurringExpenses: Double,
    recurringExpanded: Boolean,
    setRecurringExpanded: (Boolean) -> Unit,
) {
    if (oneTime.isNotEmpty()) {
        item(key = "one_time_section") {
            Animated {
                SectionDivider(
                    expanded = oneTimeExpanded,
                    setExpanded = setOneTimeExpanded,
                    title = stringResource(R.string.one_time_payments),
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    baseCurrency = currency,
                    income = oneTimeIncome,
                    expenses = oneTimeExpenses.absoluteValue
                )
            }
        }

        if (oneTimeExpanded) {
            itemsIndexed(oneTime, key = { _, item -> item.id.value }) { _, item ->
                Animated {
                    PlannedPaymentCard(
                        baseCurrency = currency,
                        categories = categories,
                        accounts = accounts,
                        plannedPayment = item,
                    ) { plannedPaymentRule ->
                        onPlannedPaymentClick(
                            nav = nav,
                            rule = plannedPaymentRule
                        )
                    }
                }
            }
        }
    }

    if (recurring.isNotEmpty()) {
        item(key = "recurring_section") {
            Animated {
                SectionDivider(
                    expanded = recurringExpanded,
                    setExpanded = setRecurringExpanded,
                    title = stringResource(R.string.recurring_payments),
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    baseCurrency = currency,
                    income = recurringIncome,
                    expenses = recurringExpenses.absoluteValue
                )
            }
        }

        if (recurringExpanded) {
            itemsIndexed(recurring, key = { _, item -> item.id.value }) { _, item ->
                Animated {
                    PlannedPaymentCard(
                        baseCurrency = currency,
                        categories = categories,
                        accounts = accounts,
                        plannedPayment = item,
                    ) { plannedPaymentRule ->
                        onPlannedPaymentClick(
                            nav = nav,
                            rule = plannedPaymentRule
                        )
                    }
                }
            }
        }
    }

    if (oneTime.isEmpty() && recurring.isEmpty()) {
        item(key = "empty_state") {
            Animated {
                NoPlannedPaymentsEmptyState()
            }
        }
    }

    item(key = "last_item_spacer") {
        Animated {
            // last spacer - scroll hack
            Spacer(Modifier.height(150.dp))
        }
    }
}

// [content], fading in as its item is added, fading out as it's removed and sliding to its new place
// when what's above it changes. In a column, as the list lays out an item's own children: a
// section's header and a card are each a spacer, then what's under it.
@Composable
private fun LazyItemScope.Animated(content: @Composable () -> Unit) {
    Column(
        Modifier.animateItem(fadeInSpec = appearTween(), placementSpec = appearTween(), fadeOutSpec = appearTween())
    ) {
        content()
    }
}

private fun onPlannedPaymentClick(
    nav: Navigation,
    rule: PlannedPaymentRule,
) {
    nav.navigateTo(
        EditPlannedScreen(
            plannedPaymentRuleId = rule.id.value,
            type = rule.type
        )
    )
}

@Composable
private fun LazyItemScope.NoPlannedPaymentsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(64.dp))

        NivyIcon(
            icon = R.drawable.ic_planned_payments,
            tint = Gray
        )

        Spacer(Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.no_planned_payments),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            ),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.no_planned_payments_description),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Gray,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        )
    }
}
