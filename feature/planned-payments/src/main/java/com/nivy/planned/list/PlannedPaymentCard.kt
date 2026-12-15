package com.nivy.planned.list

import com.nivy.design.system.colors.tinted
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.base.model.IntervalType
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.planned.edit.everyPlural
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.TransferAccounts
import com.nivy.wallet.ui.component.transaction.TypeAmountCurrency
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewPlannedPaymentRule
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.getCustomIconIdS
import com.nivy.design.system.colors.categoryColor
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDateTime
import java.util.UUID
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.typography.numberLabelMedium

@Composable
internal fun LazyItemScope.PlannedPaymentCard(
    baseCurrency: String,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    plannedPayment: PlannedPaymentRule,
    onClick: (PlannedPaymentRule) -> Unit,
) {
    Spacer(Modifier.height(12.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .clickable {
                if (accounts.find { it.id == plannedPayment.account } != null) {
                    onClick(plannedPayment)
                }
            }
            .testTag("planned_payment_card")
    ) {
        val currency = accounts.find { it.id == plannedPayment.account }?.asset?.code ?: baseCurrency

        Spacer(Modifier.height(20.dp))

        PlannedPaymentHeaderRow(
            plannedPayment = plannedPayment,
            categories = categories,
            accounts = accounts
        )

        Spacer(Modifier.height(16.dp))

        RuleTextRow(
            startDate = with(LocalTimeConverter.current) {
                plannedPayment.startDate.toLocalDateTime()
            },
            interval = plannedPayment.interval,
        )

        plannedPayment.endDate?.let { endDate ->
            Spacer(Modifier.height(4.dp))

            EndDateRow(
                endDate = with(LocalTimeConverter.current) { endDate.toLocalDateTime() },
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }

        plannedPayment.title?.let { title ->
            Spacer(Modifier.height(8.dp))

            Text(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = title.value,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        Spacer(Modifier.height(20.dp))

        TypeAmountCurrency(
            transactionType = plannedPayment.type,
            dueDate = null,
            currency = currency,
            amount = plannedPayment.amount.value
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PlannedPaymentHeaderRow(
    plannedPayment: PlannedPaymentRule,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>
) {
    val nav = navigation()

    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(20.dp))

        NivyIcon(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface, PillShape),
            icon = R.drawable.ic_planned_payments,
            tint = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.width(12.dp))

        val category =
            plannedPayment.category?.let { targetId -> categories.find { it.id == targetId } }
        if (category != null) {
            // A light tint of the category's color, its name and icon in a deeper shade of it.
            val tinted = categoryColor(category.color.value).tinted(MaterialTheme.colorScheme.surfaceVariant)
            NivyButton(
                iconTint = tinted.content,
                iconStart = getCustomIconIdS(
                    category.icon?.id,
                    R.drawable.ic_custom_category_s
                ),
                text = category.name.value,
                backgroundColor = tinted.fill,
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    color = tinted.content,
                    fontWeight = FontWeight.ExtraBold
                ),
                padding = 8.dp,
                iconEdgePadding = 8.dp,
                // As much room after the text as before the icon's drawing.
                textEdgePadding = 14.dp
            ) {
                nav.navigateTo(
                    TransactionsScreen(
                        accountId = null,
                        categoryId = category.id.value
                    )
                )
            }

            Spacer(Modifier.width(12.dp))
        }

        val account = accounts.find { it.id == plannedPayment.account }
        if (plannedPayment.type == TransactionType.TRANSFER) {
            // Both its accounts, as a transfer's card shows them.
            TransferAccounts(
                account = account,
                toAccount = accounts.find { it.id == plannedPayment.toAccount },
                accountColors = false,
            )
        } else {
            NivyButton(
                backgroundColor = MaterialTheme.colorScheme.surface,
                text = account?.name?.value ?: stringResource(R.string.deleted),
                iconTint = MaterialTheme.colorScheme.onSurface,
                iconStart = getCustomIconIdS(account?.icon?.id, R.drawable.ic_custom_account_s),
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                ),
                padding = 8.dp,
                iconEdgePadding = 8.dp,
                // As much room after the text as before the icon's drawing.
                textEdgePadding = 14.dp
            ) {
                account?.let {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = account.id.value,
                            categoryId = null
                        )
                    )
                }
            }
        }
    }
}

// "Planned for" the date of a one-time payment, or how often a repeating one falls and from when,
// in the editor's words: "Every month from Dec 1".
@Composable
private fun RuleTextRow(
    startDate: LocalDateTime,
    interval: PlannedPaymentInterval?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        // Payments to come, in the shade of orange that reads on the card.
        val color = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant)
        val startDateFormatted = with(LocalTimeFormatter.current) {
            startDate.format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
        }
        if (interval == null) {
            Text(
                text = stringResource(R.string.planned_for_uppercase),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = color,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                modifier = Modifier.padding(bottom = 1.dp),
                text = startDateFormatted,
                style = MaterialTheme.typography.numberLabelMedium.copy(
                    color = color,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        } else {
            Text(
                text = stringResource(
                    R.string.schedule_from,
                    pluralStringResource(everyPlural(interval.type), interval.n.value, interval.n.value),
                    startDateFormatted,
                ),
                style = MaterialTheme.typography.numberLabelMedium.copy(
                    color = color,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        Spacer(Modifier.width(24.dp))
    }
}

/** The last day a repeating plan falls on, on its card. */
@Composable
internal fun EndDateRow(endDate: LocalDateTime, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = stringResource(
            R.string.ends_date,
            with(LocalTimeFormatter.current) {
                endDate.format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
            }
        ),
        style = MaterialTheme.typography.numberLabelMedium.copy(
            color = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant),
            fontWeight = FontWeight.ExtraBold
        )
    )
}

@Preview
@Composable
private fun Preview_oneTime() {
    NivyPreview {
        LazyColumn(Modifier.fillMaxSize()) {
            val cash = previewAccount("Cash", color = Green, currency = "BGN")
            val food = Category(
                name = NotBlankTrimmedString.unsafe("Food"),
                color = ColorInt(Blue.toArgb()),
                icon = null,
                id = CategoryId(UUID.randomUUID()),
                orderNum = 0.0,
            )

            item {
                Spacer(Modifier.height(68.dp))

                PlannedPaymentCard(
                    baseCurrency = "BGN",
                    categories = persistentListOf(food),
                    accounts = persistentListOf(cash),
                    plannedPayment = previewPlannedPaymentRule(
                        account = cash.id,
                        title = "Lidl pazar",
                        category = food.id,
                        amount = 250.75,
                        startDate = Instant.now().plus(5, ChronoUnit.DAYS),
                        type = TransactionType.EXPENSE,
                    )
                ) {}
            }
        }
    }
}

@Preview
@Composable
private fun Preview_recurring() {
    NivyPreview {
        LazyColumn(Modifier.fillMaxSize()) {
            val account = previewAccount("Revolut", color = Blue, currency = "BGN")
            val shisha = Category(
                name = NotBlankTrimmedString.unsafe("Shisha"),
                color = ColorInt(Orange.toArgb()),
                icon = null,
                id = CategoryId(UUID.randomUUID()),
                orderNum = 0.0,
            )

            item {
                Spacer(Modifier.height(68.dp))

                PlannedPaymentCard(
                    baseCurrency = "BGN",
                    categories = persistentListOf(shisha),
                    accounts = persistentListOf(account),
                    plannedPayment = previewPlannedPaymentRule(
                        account = account.id,
                        title = "Tabu",
                        category = shisha.id,
                        amount = 250.75,
                        startDate = Instant.now().plus(5, ChronoUnit.DAYS),
                        type = TransactionType.EXPENSE,
                        interval = 1 to IntervalType.MONTH,
                    )
                ) {}
            }
        }
    }
}
