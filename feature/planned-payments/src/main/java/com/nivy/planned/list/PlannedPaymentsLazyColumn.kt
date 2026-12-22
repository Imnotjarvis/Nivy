package com.nivy.planned.list

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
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
import com.nivy.wallet.ui.component.transaction.DueSectionHeader
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.appearTween
import com.nivy.wallet.ui.theme.components.IconSize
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.systemBars.asPaddingValues(),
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
    val rows = Rows(nav = nav, currency = currency, categories = categories, accounts = accounts)

    if (oneTime.isNotEmpty()) {
        section(
            key = "one_time_section",
            title = R.string.one_time_payments,
            rows = rows,
            plans = oneTime,
            income = oneTimeIncome,
            expenses = oneTimeExpenses,
            expanded = oneTimeExpanded,
            setExpanded = setOneTimeExpanded,
        )
    }

    if (oneTime.isNotEmpty() && recurring.isNotEmpty()) {
        item(key = "sections_apart") {
            Animated {
                Spacer(Modifier.height(SectionsApart))
            }
        }
    }

    if (recurring.isNotEmpty()) {
        section(
            key = "recurring_section",
            title = R.string.recurring_payments,
            rows = rows,
            plans = recurring,
            income = recurringIncome,
            expenses = recurringExpenses,
            expanded = recurringExpanded,
            setExpanded = setRecurringExpanded,
        )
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

/** What every plan's row is drawn with, and where a tap on one goes. */
private class Rows(
    val nav: Navigation,
    val currency: String,
    val categories: ImmutableList<Category>,
    val accounts: ImmutableList<Account>,
)

/**
 * A section as one panel, as Upcoming is: its header, which folds it, the first piece, then its
 * [plans] while it's [expanded], a piece each, the last rounding the panel's bottom. Folded, the
 * header is the panel alone.
 */
private fun LazyListScope.section(
    key: String,
    @StringRes title: Int,
    rows: Rows,
    plans: ImmutableList<PlannedPaymentRule>,
    income: Double,
    expenses: Double,
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
) {
    item(key = key) {
        Animated {
            DueSectionHeader(
                expanded = expanded,
                title = stringResource(title),
                titleColor = MaterialTheme.colorScheme.onSurface,
                baseCurrency = rows.currency,
                income = income,
                expenses = expenses.absoluteValue,
                setExpanded = setExpanded,
            )
        }
    }

    if (expanded) {
        itemsIndexed(plans, key = { _, item -> item.id.value }) { index, item ->
            Animated {
                PlannedPaymentRow(
                    baseCurrency = rows.currency,
                    categories = rows.categories,
                    accounts = rows.accounts,
                    plannedPayment = item,
                    piece = PanelPiece(first = false, last = index == plans.lastIndex),
                ) { plannedPaymentRule ->
                    onPlannedPaymentClick(
                        nav = rows.nav,
                        rule = plannedPaymentRule
                    )
                }
            }
        }
    }
}

// Sections as far apart as Transactions' Upcoming and Overdue; the first as far under the page's
// title, which ends with as much room.
private val SectionsApart = 24.dp

// [content], fading in as its item is added, fading out as it's removed and sliding to its new place
// when what's above it changes. In a column, as the list lays out an item's own children: the page's
// header is its title between two spacers.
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
            icon = R.drawable.ic_planned_payments_l,
            size = IconSize.Page,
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
