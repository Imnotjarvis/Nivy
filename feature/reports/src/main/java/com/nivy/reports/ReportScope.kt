package com.nivy.reports

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.capitalizeLocal
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.unbroken

/**
 * What a report covers, part by part, in words: its period as the filter's period row writes it,
 * then its accounts, categories and types ("2 accounts", "all categories", "income and expenses"),
 * one account or category by its name. The amounts, keywords and tags follow when the filter sets
 * them, a part each: the range in [currency], one keyword or tag by its name, more as a count.
 */
@Composable
@ReadOnlyComposable
internal fun reportScope(
    filter: ReportFilter,
    accounts: List<Account>,
    categories: List<Category>,
    tags: List<Tag>,
    currency: String,
): List<String> = listOfNotNull(
    filter.period?.let { periodInWords(it) },
    accountsInWords(chosen = filter.accounts, all = accounts),
    categoriesInWords(chosen = filter.categories, all = categories),
    typesInWords(filter.trnTypes),
    amountsInWords(min = filter.minAmount, max = filter.maxAmount, currency = currency),
    namedOrCounted(
        names = filter.includeKeywords,
        count = filter.includeKeywords.size,
        one = R.string.report_scope_with_keyword,
        more = R.plurals.report_scope_with_keywords,
    ),
    namedOrCounted(
        names = filter.excludeKeywords,
        count = filter.excludeKeywords.size,
        one = R.string.report_scope_without_keyword,
        more = R.plurals.report_scope_without_keywords,
    ),
    namedOrCounted(
        names = tagNames(filter.includedTags, tags),
        count = filter.includedTags.size,
        one = R.string.report_scope_tagged,
        more = R.plurals.report_scope_with_tags,
    ),
    namedOrCounted(
        names = tagNames(filter.excludedTags, tags),
        count = filter.excludedTags.size,
        one = R.string.report_scope_not_tagged,
        more = R.plurals.report_scope_without_tags,
    ),
)

/** [period] as the filter's period row writes it: "December", "Oct 1 - Dec 31". */
@Composable
@ReadOnlyComposable
internal fun periodInWords(period: TimePeriod): String = period.toDisplay(
    startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
    timeProvider = LocalTimeProvider.current,
    timeConverter = LocalTimeConverter.current,
    timeFormatter = LocalTimeFormatter.current,
    inSentence = true,
).capitalizeLocal()

@Composable
@ReadOnlyComposable
private fun accountsInWords(chosen: List<Account>, all: List<Account>): String {
    val ids = chosen.map { it.id }.toSet()
    return when {
        all.all { it.id in ids } -> stringResource(R.string.report_scope_all_accounts)
        chosen.size == 1 -> chosen.single().name.value
        else -> pluralStringResource(R.plurals.report_scope_accounts, chosen.size, chosen.size)
    }
}

@Composable
@ReadOnlyComposable
private fun categoriesInWords(chosen: List<Category>, all: List<Category>): String {
    val ids = chosen.map { it.id }.toSet()
    return when {
        all.all { it.id in ids } -> stringResource(R.string.report_scope_all_categories)
        chosen.size == 1 -> chosen.single().name.value
        else -> pluralStringResource(R.plurals.report_scope_categories, chosen.size, chosen.size)
    }
}

// Plain words, in the app's order: "income", "income and expenses", "income, expenses and transfers".
@Composable
@ReadOnlyComposable
private fun typesInWords(types: List<TransactionType>): String? {
    val words = TransactionType.entries.filter { it in types }.map { type ->
        when (type) {
            TransactionType.INCOME -> stringResource(R.string.income_lowercase)
            TransactionType.EXPENSE -> stringResource(R.string.expenses_lowercase)
            TransactionType.TRANSFER -> stringResource(R.string.report_scope_transfers)
        }
    }
    return when (words.size) {
        0 -> null
        1 -> words.single()
        2 -> stringResource(R.string.report_scope_two, words[0], words[1])
        else -> stringResource(R.string.report_scope_three, words[0], words[1], words[2])
    }
}

// The amounts the filter keeps, both ends included: "50.00 to 2,000.00 EUR", "50.00 EUR or more". They
// bound income and expenses alike, and hide with either.
@Composable
@ReadOnlyComposable
private fun amountsInWords(min: Double?, max: Double?, currency: String): String? = when {
    min != null && max != null -> stringResource(
        R.string.report_scope_amounts_between,
        formatAmount(min, currency, kind = AmountKind.Flow),
        amountAndCode(max, currency, AmountKind.Flow),
    )

    min != null -> stringResource(R.string.report_scope_amounts_from, amountAndCode(min, currency, AmountKind.Flow))
    max != null -> stringResource(R.string.report_scope_amounts_up_to, amountAndCode(max, currency, AmountKind.Flow))
    else -> null
}

// The tags' names, of those still among [all].
private fun tagNames(ids: List<TagId>, all: List<Tag>): List<String> =
    ids.mapNotNull { id -> all.firstOrNull { it.id == id }?.name?.value }

// None set adds no part. One is said by its name, more by their count, and so is a tag no longer found.
@Composable
@ReadOnlyComposable
private fun namedOrCounted(names: List<String>, count: Int, @StringRes one: Int, @PluralsRes more: Int): String? =
    when {
        count == 0 -> null
        count == 1 && names.size == 1 -> stringResource(one, names.single())
        else -> pluralStringResource(more, count, count)
    }

/**
 * The scope as one grey line under the title, its parts between middle dots. It wraps between
 * parts only: a part's spaces and hyphens don't break. A tap opens the filter, the action TalkBack
 * reads as "Edit filter".
 */
@Composable
internal fun ScopeLine(parts: List<String>, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.report_edit_filter),
                role = Role.Button,
                onClick = onEdit,
            )
            .padding(horizontal = 24.dp, vertical = 4.dp),
        text = parts.joinToString(separator = "\u00A0· ") {
            it.unbroken().replace("-", "-$WordJoiner")
        },
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

// Invisible, it keeps the characters either side of it on one line.
private const val WordJoiner = "\u2060"
