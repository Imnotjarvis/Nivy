package com.nivy.loans.loandetails

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanRecordType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.colors.isDarkColor
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.toComposeColor
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.typography.numberLabelMedium
import com.nivy.design.system.typography.numberTitleLarge
import com.nivy.design.utils.StatusBarDarkText
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.wallet.domain.pure.loan.LoanProgress
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.humanReadableType
import com.nivy.wallet.ui.component.ItemStatisticToolbar
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.ItemIconMDefaultIcon
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.ProgressBar
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format

/**
 * A loan's page header, in a tint of the loan's color: the toolbar, the loan's icon, name, type and
 * date, and what's left of it, with "left" after it. Under it, a panel in the page's color, as an
 * account's tiles are on its header: what was paid back of the loan, with its bar, the interest paid,
 * when there's some, and Add payment.
 */
@Composable
internal fun Header(
    loan: Loan,
    baseCurrency: String,
    progress: LoanProgress,
    itemColor: Color,
    onEditLoan: () -> Unit,
    onDeleteLoan: () -> Unit,
    selectedLoanAccount: Account? = null,
    onAddRecord: () -> Unit
) {
    val contrastColor = readableOn(itemColor)

    val darkColor = isDarkColor(itemColor)
    StatusBarDarkText(darkText = !darkColor)

    Column(
        modifier = Modifier.background(itemColor)
    ) {
        ItemStatisticToolbar(
            onEdit = onEditLoan,
            onDelete = onDeleteLoan
        )

        Spacer(Modifier.height(24.dp))

        LoanItem(
            loan = loan,
            contrastColor = contrastColor,
        ) {
            onEditLoan()
        }

        // What's left, as on the list; the amount itself is changed in Edit.
        FigureAndWord(
            modifier = Modifier
                // 16 dp at the end, not 24: with them, a figure in the millions just fits a phone 360 dp wide.
                .padding(start = 32.dp, end = 16.dp)
                .testTag("loan_amount"),
            currency = baseCurrency,
            figure = progress.left,
            figureColor = contrastColor,
            word = stringResource(R.string.loan_left),
            wordColor = loan.color.value.toComposeColor().onTint(itemColor),
        )

        Spacer(Modifier.height(20.dp))

        PaidBackPanel(
            baseCurrency = baseCurrency,
            progress = progress,
            paidKind = paymentKind(loan.type, LoanRecordType.DECREASE),
            selectedLoanAccount = selectedLoanAccount,
            onAddRecord = onAddRecord
        )

        Spacer(Modifier.height(20.dp))
    }
}

/**
 * What's left of the loan, a page's [figure], with the [word] that says what it is after it, on its
 * baseline, in [wordColor]: "1,100.00 EUR left". The word goes under a figure that leaves it no room.
 */
@Composable
private fun FigureAndWord(
    currency: String,
    figure: Double,
    figureColor: Color,
    word: String,
    wordColor: Color,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BalanceRow(
            modifier = Modifier.alignByBaseline(),
            textColor = figureColor,
            currency = currency,
            balance = figure,
            kind = AmountKind.Balance,
        )

        Text(
            modifier = Modifier.alignByBaseline(),
            text = word,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = wordColor,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun LoanItem(
    loan: Loan,
    contrastColor: Color,

    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = 22.dp, end = 24.dp)
            .clickableNoIndication(rememberInteractionSource()) {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        ItemIconMDefaultIcon(
            iconName = loan.icon?.id,
            defaultIcon = R.drawable.ic_custom_loan_m,
            tint = contrastColor
        )

        Spacer(Modifier.width(8.dp))

        Column {
            // The type goes under a name that leaves it no room.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    modifier = Modifier.testTag("loan_name"),
                    text = loan.name.value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = contrastColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                )

                Text(
                    text = loan.humanReadableType(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        // The loan's color, deepened or lightened until it reads on its header.
                        color = loan.color.value.toComposeColor().let { color ->
                            color.onTint(color.headerTintOver(MaterialTheme.colorScheme.surface))
                        },
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            loan.dateTime?.let {
                Text(
                    text = with(LocalTimeFormatter.current) {
                        it.format(TimeFormatter.Style.DateOnly(includeWeekDay = true))
                    },
                    style = MaterialTheme.typography.numberLabelMedium.copy(
                        color = contrastColor,
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }
    }
}

/**
 * What was paid back of the loan, on a panel in the page's color, 16 dp from the screen's sides:
 * "Paid back" in grey with the loan's account at the row's end, which opens its transactions; the
 * amount; its bar; and its share of the loan in grey. Then, when some was paid, the interest the
 * same way, with no bar; and the main action, Add payment. What was paid, the interest too, hides by
 * its [paidKind]. While only some amounts are hidden, the bar and the line under it are left out: the
 * share would tell what's left from what was paid, and the loan's amount hides with any.
 */
@Composable
private fun PaidBackPanel(
    baseCurrency: String,
    progress: LoanProgress,
    paidKind: AmountKind,
    selectedLoanAccount: Account?,

    onAddRecord: () -> Unit
) {
    val panel = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val nav = navigation()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(panel)
            .padding(top = 16.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelLabel(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.loan_paid_back_label),
            )

            if (selectedLoanAccount != null) {
                Spacer(Modifier.width(8.dp))

                AccountChip(account = selectedLoanAccount) {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = selectedLoanAccount.id.value,
                            categoryId = null
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        PanelFigure(
            modifier = Modifier.testTag("amount_paid"),
            amount = progress.paid,
            currency = baseCurrency,
            kind = paidKind,
        )

        if (!AmountPrivacy.hidesHint(AmountKind.Mixed)) {
            Spacer(Modifier.height(12.dp))

            ProgressBar(
                modifier = Modifier.padding(horizontal = 16.dp),
                notFilledColor = MaterialTheme.colorScheme.surfaceVariant,
                percent = progress.percentPaid
            )

            Spacer(Modifier.height(8.dp))

            Text(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("percent_paid"),
                text = stringResource(
                    R.string.loan_share_of,
                    percent(progress.percentPaid),
                    amountAndCode(progress.total, baseCurrency)
                ),
                style = MaterialTheme.typography.labelMedium.copy(color = grey, fontWeight = FontWeight.Normal)
            )
        }

        if (progress.interestPaid > 0.0) {
            Spacer(Modifier.height(24.dp))

            PanelLabel(
                modifier = Modifier.padding(horizontal = 16.dp),
                text = stringResource(R.string.loan_interest_paid_label),
            )

            Spacer(Modifier.height(4.dp))

            PanelFigure(
                modifier = Modifier.testTag("interest_paid"),
                amount = progress.interestPaid,
                currency = baseCurrency,
                kind = paidKind,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("loan_interest_not_counted"),
                // Interest isn't part of what was borrowed, so it adds nothing to what's paid back.
                text = stringResource(R.string.loan_interest_not_counted),
                style = MaterialTheme.typography.labelMedium.copy(color = grey, fontWeight = FontWeight.Normal)
            )
        }

        Spacer(Modifier.height(24.dp))

        // The loan's main action, in the accent as every main action is, 8 dp in from the panel's
        // sides and bottom, as a tile's button is.
        NivyButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            text = stringResource(R.string.loan_add_payment),
            backgroundColor = Nivy,
            shape = nestedShape(8.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = readableOn(Nivy),
                fontWeight = FontWeight.Bold
            ),
            wrapContentMode = false
        ) {
            onAddRecord()
        }
    }
}

// A small grey label over a figure, in regular weight, so the figure leads.
@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier,
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
    )
}

// A figure with its code, as a tile's: the number bold, the code not, in the text's color. It hides
// by its [kind].
@Composable
private fun PanelFigure(amount: Double, currency: String, kind: AmountKind, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.padding(horizontal = 16.dp),
        text = figureAndCode(amount.format(currency, kind), currency),
        style = MaterialTheme.typography.numberTitleLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Normal
        )
    )
}

/**
 * The loan's account as a plain pill, as a transaction row's account is, in the panels' neutral
 * color, not the loan's: its icon and name. It opens the account's transactions.
 */
@Composable
private fun AccountChip(account: Account, onClick: () -> Unit) {
    val fill = MaterialTheme.colorScheme.surfaceVariant
    val content = readableOn(fill)
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(fill, PillShape)
            .clickable(onClick = onClick)
            .testTag("loan_account"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(8.dp))

        ItemIconSDefaultIcon(
            iconName = account.icon?.id,
            defaultIcon = R.drawable.ic_custom_account_s,
            tint = content
        )

        Spacer(Modifier.width(4.dp))

        Text(
            text = account.name.value,
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium.copy(
                color = content,
                fontWeight = FontWeight.ExtraBold
            )
        )

        // As much room after the text as before the icon's drawing, which sits a few dp inside its
        // box.
        Spacer(Modifier.width(14.dp))
    }
}
