package com.nivy.planned.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.planned.edit.ScheduleShown
import com.nivy.planned.edit.endsText
import com.nivy.planned.edit.scheduleShown
import com.nivy.planned.edit.scheduleText
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.SignedAmount
import com.nivy.wallet.ui.component.transaction.TransferAccounts
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewPlannedPaymentRule
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.getCustomIconIdS
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * A planned payment as a row of its section's panel, as [piece] places it, laid out as a
 * transaction's row is: its title, two lines at most, with its signed amount at the end, green for
 * money in and otherwise in the text's color; under them, in its editor's words, a line for when it
 * falls, in orange, and one for when it ends, in grey; then its chips. Without a title, its chips
 * take the title's place. The row is the tap target: it opens the plan, unless its account is gone.
 */
@Composable
internal fun PlannedPaymentRow(
    baseCurrency: String,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    plannedPayment: PlannedPaymentRule,
    piece: PanelPiece,
    onClick: (PlannedPaymentRule) -> Unit,
) {
    val account = accounts.find { it.id == plannedPayment.account }
    val title = plannedPayment.title?.value
    val chips = @Composable { chipsModifier: Modifier ->
        PlannedPaymentChips(
            modifier = chipsModifier,
            plannedPayment = plannedPayment,
            categories = categories,
            accounts = accounts,
        )
    }
    Column(
        modifier = Modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                if (account != null) {
                    onClick(plannedPayment)
                }
            }
            .testTag("planned_payment_row")
            .padding(horizontal = RowSide)
            .padding(
                top = if (piece.first) PanelEdge else RowEdge,
                bottom = if (piece.last) PanelEdge else RowEdge
            )
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (title == null) {
                chips(Modifier.weight(1f))
            } else {
                Text(
                    modifier = Modifier.weight(1f),
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            // Beside chips, in the middle of their first line; beside a title, on its first line.
            Box(
                modifier = Modifier.heightIn(min = if (title == null) ChipHeight else 0.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                SignedAmount(
                    type = plannedPayment.type,
                    amount = plannedPayment.amount.value,
                    currency = account?.asset?.code ?: baseCurrency,
                    // Money in green, as read on the panel; money out and a transfer, money that
                    // only moves, in the text's color.
                    color = if (plannedPayment.type == TransactionType.INCOME) {
                        incomeGreen(MaterialTheme.colorScheme.surfaceVariant)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }

        ScheduleNotes(plannedPayment)

        if (title != null) {
            Spacer(Modifier.height(8.dp))
            chips(Modifier)
        }
    }
}

// Under the title, or the chips in its place, a line each, as the plan's editor says them: when it
// falls, "Every month from Dec 1" or "Planned for Dec 12", in the orange of what's to come on the
// panel, and, for one that ends, "Ends Nov 30, 2027" in grey.
@Composable
private fun ScheduleNotes(plannedPayment: PlannedPaymentRule) {
    val schedule = with(LocalTimeConverter.current) {
        scheduleShown(
            startDate = plannedPayment.startDate.toLocalDateTime(),
            intervalN = plannedPayment.interval?.n?.value,
            intervalType = plannedPayment.interval?.type,
            oneTime = plannedPayment.interval == null,
            endDate = plannedPayment.endDate?.toLocalDateTime(),
        )
    }
    val style = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Normal
    )

    Spacer(Modifier.height(4.dp))
    Text(
        text = scheduleText(schedule),
        style = style.copy(color = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant))
    )

    val until = (schedule as? ScheduleShown.Repeating)?.until
    if (until != null) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = endsText(until),
            style = style
        )
    }
}

/**
 * The plan's chips, 8 dp apart on as many lines as they take, as a transaction row's: its
 * category's, a tint of its color, and its account's, or a transfer's two accounts. A chip opens
 * its category's or its account's transactions; a deleted account's says so, and opens nothing.
 */
@Composable
private fun PlannedPaymentChips(
    plannedPayment: PlannedPaymentRule,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                pickedIcon = true,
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
        }

        val account = accounts.find { it.id == plannedPayment.account }
        if (plannedPayment.type == TransactionType.TRANSFER) {
            // Both its accounts, as a transfer's row shows them.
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
                pickedIcon = true,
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

// As a transaction's row: its content 16 dp in from the panel's sides, 12 dp from the next row's
// and 16 dp from the panel's own ends; an amount beside chips is in the middle of their first
// line, 32 dp tall.
private val RowSide = 16.dp
private val RowEdge = 12.dp
private val PanelEdge = 16.dp
private val ChipHeight = 32.dp

@Preview
@Composable
private fun Preview_oneTime() {
    NivyPreview {
        val cash = previewAccount("Cash", color = Green, currency = "BGN")
        val food = Category(
            name = NotBlankTrimmedString.unsafe("Food"),
            color = ColorInt(Blue.toArgb()),
            icon = null,
            id = CategoryId(UUID.randomUUID()),
            orderNum = 0.0,
        )

        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(68.dp))

            PlannedPaymentRow(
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
                ),
                piece = PanelPiece.Alone,
            ) {}
        }
    }
}

@Preview
@Composable
private fun Preview_recurring() {
    NivyPreview {
        val account = previewAccount("Revolut", color = Blue, currency = "BGN")
        val shisha = Category(
            name = NotBlankTrimmedString.unsafe("Shisha"),
            color = ColorInt(Orange.toArgb()),
            icon = null,
            id = CategoryId(UUID.randomUUID()),
            orderNum = 0.0,
        )

        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(68.dp))

            PlannedPaymentRow(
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
                ),
                piece = PanelPiece.Alone,
            ) {}
        }
    }
}
