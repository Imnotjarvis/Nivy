package com.nivy.categories

import com.nivy.design.system.colors.headerTintOver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.nivy.design.utils.outlineBehind
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.wallet.utils.balancePrefix
import com.nivy.wallet.utils.flowKind
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.TwoAmountsRow
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.incomeGreen
import androidx.compose.material3.MaterialTheme

/**
 * A category as a card, as an account is on the Accounts tab: its header in a tint of its color,
 * with its name and this month's balance; then, unless [compactModeEnabled], this month's income
 * and expenses, in the order an account has them. The month is said once, over the cards; the
 * first, [spaceAbove] under it, is nearer it than the cards are to each other.
 */
@Composable
internal fun CategoryCard(
    currency: String,
    categoryData: CategoryData,
    compactModeEnabled: Boolean,
    spaceAbove: Dp = 16.dp,
    onClick: () -> Unit
) {
    Spacer(Modifier.height(spaceAbove))
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            // Behind the content: the colored header covers it, so it frames only the rest.
            .outlineBehind(2.dp, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .clickable(
                onClick = onClick
            )
    ) {
        CategoryHeader(
            categoryData = categoryData,
            currency = currency,
            contrastColor = readableOn(
                categoryColor(categoryData.category.color.value).headerTintOver(MaterialTheme.colorScheme.surface)
            )
        )

        if (!compactModeEnabled) {
            Spacer(Modifier.height(12.dp))

            // Each figure has the glyph Home's cards have, and its label only for TalkBack.
            TwoAmountsRow(
                startLabel = stringResource(R.string.month_income),
                startAmount = categoryData.monthlyIncome,
                endLabel = stringResource(R.string.month_expenses),
                endAmount = categoryData.monthlyExpenses,
                currency = currency,
                // Green as on Home's cards, also in minimal colors; money out in the text's
                // color, as amounts are.
                startColor = incomeGreen(MaterialTheme.colorScheme.surface),
                startIcon = R.drawable.ic_income,
                endIcon = R.drawable.ic_expense,
                startKind = AmountKind.Income,
                endKind = AmountKind.Spending,
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CategoryHeader(
    categoryData: CategoryData,
    currency: String,
    contrastColor: Color,
) {
    val category = categoryData.category
    val balanceKind = flowKind(categoryData.monthlyIncome, categoryData.monthlyExpenses)
    val balancePrefixValue = balancePrefix(
        income = categoryData.monthlyIncome,
        expenses = categoryData.monthlyExpenses
    )?.takeUnless { AmountPrivacy.hidesSign(balanceKind) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // A tint of the category's color, stronger on dark themes.
            .background(categoryColor(category.color.value).headerTintOver(MaterialTheme.colorScheme.surface))
    ) {
        Spacer(Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(20.dp))

            ItemIconSDefaultIcon(
                iconName = category.icon?.id,
                defaultIcon = R.drawable.ic_custom_category_s,
                tint = contrastColor
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = category.name.value,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = contrastColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        Spacer(Modifier.height(4.dp))

        BalanceRow(
            modifier = Modifier.align(Alignment.CenterHorizontally),

            textColor = contrastColor,
            currency = currency,
            balance = categoryData.monthlyBalance,

            // As an account card's: a step under a page's figure.
            balanceFontSize = 24.sp,

            balanceAmountPrefix = balancePrefixValue,
            kind = balanceKind,
        )

        Spacer(Modifier.height(16.dp))
    }
}
