package com.nivy.loans.loan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.toComposeColor
import com.nivy.design.utils.outlineBehind
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.ui.R
import com.nivy.wallet.humanReadableType
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.ProgressBar
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.getDefaultFIATCurrency

/**
 * An open loan's card, as an account's is: its header in a tint of the loan's color, with its icon,
 * its name, cut short on one line, and its type, then what's left of it, with "left" after it; under
 * the header, on the page's color inside the card's outline, its bar of what's paid back and a grey
 * line saying how much of how much. The whole card opens the loan.
 */
@Composable
internal fun LoanCard(
    displayLoan: DisplayLoan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currency = displayLoan.currencyCode ?: getDefaultFIATCurrency().currencyCode
    Column(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            // Behind the content: the colored header covers it, so it frames only the rest.
            .outlineBehind(2.dp, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .testTag("loan_item")
            .clickable(onClick = onClick)
    ) {
        LoanCardHeader(displayLoan = displayLoan, currency = currency)

        Spacer(Modifier.height(16.dp))

        // In line with the header's icon.
        ProgressBar(
            modifier = Modifier.padding(horizontal = CardInside),
            notFilledColor = MaterialTheme.colorScheme.surfaceVariant,
            percent = displayLoan.percentPaid,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            modifier = Modifier.padding(horizontal = CardInside),
            text = stringResource(
                R.string.loan_paid_back_of,
                displayLoan.amountPaid.format(currency),
                amountAndCode(displayLoan.loanTotalAmount, currency),
            ),
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Normal
            )
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LoanCardHeader(displayLoan: DisplayLoan, currency: String) {
    val loan = displayLoan.loan
    // A tint of the loan's color, as an account's header is. Its labels are in the color itself,
    // deepened or lightened until they read on it; its money is in the text's color.
    val color = loan.color.value.toComposeColor()
    val headerColor = color.headerTintOver(MaterialTheme.colorScheme.surface)
    val contrastColor = readableOn(headerColor)
    val secondaryColor = color.onTint(headerColor)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerColor)
    ) {
        Spacer(Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(CardInside))

            ItemIconSDefaultIcon(
                iconName = loan.icon?.id,
                defaultIcon = R.drawable.ic_custom_loan_s,
                tint = contrastColor
            )

            Spacer(Modifier.width(8.dp))

            // A long name gives way to the type after it, which would otherwise be pushed out.
            Text(
                modifier = Modifier.weight(1f, fill = false),
                text = loan.name.value,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = contrastColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = loan.humanReadableType(),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = secondaryColor,
                    fontWeight = FontWeight.Bold
                )
            )

            Spacer(Modifier.width(CardInside))
        }

        Spacer(Modifier.height(4.dp))

        FigureAndWord(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            currency = currency,
            figure = displayLoan.loanTotalAmount - displayLoan.amountPaid,
            figureColor = contrastColor,
            word = stringResource(R.string.loan_left),
            wordColor = secondaryColor,
            figureSize = CardFigureSize,
        )

        Spacer(Modifier.height(16.dp))
    }
}

/**
 * A loan's figure, at [figureSize] or, without one, a page's 32 sp, with the [word] that says what
 * it is after it, on its baseline, in [wordColor]: "1,100.00 EUR left".
 */
@Composable
internal fun FigureAndWord(
    currency: String,
    figure: Double,
    figureColor: Color,
    word: String,
    wordColor: Color,
    modifier: Modifier = Modifier,
    figureSize: TextUnit? = null,
) {
    Row(modifier = modifier) {
        BalanceRow(
            modifier = Modifier.alignByBaseline(),
            textColor = figureColor,
            currency = currency,
            balance = figure,
            balanceFontSize = figureSize,
        )

        Spacer(Modifier.width(8.dp))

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

// How far in from a card's sides its header's icon and what's under the header start.
private val CardInside = 20.dp

// A step under a page's figure, as an account card's is.
private val CardFigureSize = 24.sp
