package com.nivy.reports

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.ui.theme.components.ListItemFlowRow

// The filter sheet's sections of lists: the accounts and categories to choose from, and the tags.

/** Every account, to choose those the report keeps; none chosen, the filter can't apply. */
@Composable
internal fun AccountsSection(
    all: List<Account>,
    filter: ReportFilter,
    onSetFilter: (ReportFilter) -> Unit,
) {
    val chosen = filter.accounts.map { it.id }.toSet()
    ChoicesHeading(
        title = stringResource(R.string.accounts),
        chosen = all.count { it.id in chosen },
        total = all.size,
        words = AccountWords,
        onChooseAll = { every -> onSetFilter(filter.copy(accounts = if (every) all else emptyList())) },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow {
        all.forEach { account ->
            ListItem(
                icon = account.icon?.id,
                defaultIcon = R.drawable.ic_custom_account_s,
                text = account.name.value,
                selected = account.id in chosen,
            ) { selected ->
                // Kept in the list's order, so a filter with all of them is the one a new filter starts as.
                val ids = if (selected) chosen - account.id else chosen + account.id
                onSetFilter(filter.copy(accounts = all.filter { it.id in ids }))
            }
        }
    }
}

/** Every category, to choose those the report keeps; none chosen, the filter can't apply. */
@Composable
internal fun CategoriesSection(
    all: List<Category>,
    filter: ReportFilter,
    onSetFilter: (ReportFilter) -> Unit,
) {
    val chosen = filter.categories.map { it.id }.toSet()
    ChoicesHeading(
        title = stringResource(R.string.categories),
        chosen = all.count { it.id in chosen },
        total = all.size,
        words = CategoryWords,
        onChooseAll = { every -> onSetFilter(filter.copy(categories = if (every) all else emptyList())) },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow {
        all.forEach { category ->
            ListItem(
                icon = category.icon?.id,
                defaultIcon = R.drawable.ic_custom_category_s,
                text = category.name.value,
                selected = category.id in chosen,
            ) { selected ->
                val ids = if (selected) chosen - category.id else chosen + category.id
                onSetFilter(filter.copy(categories = all.filter { it.id in ids }))
            }
        }
    }
}

/**
 * The tags a transaction must have, and those it mustn't: a group each, every tag with a × that
 * takes it out, and after them the offer to add one, which opens the tag picker for that group.
 * A tag the [tags] no longer have isn't shown.
 */
@Composable
internal fun TagsSection(
    filter: ReportFilter,
    tags: Map<TagId, Tag>,
    onAddIncludedTag: () -> Unit,
    onAddExcludedTag: () -> Unit,
    onSetFilter: (ReportFilter) -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.tags),
        note = null,
    )

    Spacer(Modifier.height(16.dp))

    ChipGroup(
        label = stringResource(R.string.report_filter_tagged),
        items = filter.includedTags.mapNotNull { tags[it] },
        name = { it.name.value },
        offer = stringResource(R.string.report_filter_add_tag),
        onAdd = onAddIncludedTag,
        onRemove = { tag -> onSetFilter(filter.copy(includedTags = filter.includedTags - tag.id)) },
    )

    Spacer(Modifier.height(16.dp))

    ChipGroup(
        label = stringResource(R.string.report_filter_not_tagged),
        items = filter.excludedTags.mapNotNull { tags[it] },
        name = { it.name.value },
        offer = stringResource(R.string.report_filter_add_tag),
        onAdd = onAddExcludedTag,
        onRemove = { tag -> onSetFilter(filter.copy(excludedTags = filter.excludedTags - tag.id)) },
    )
}

// A list's title and how many of it are chosen: the only one there is, all, some of all, or none
// yet, which Apply waits for. At the row's end, Clear all once every one is chosen, Select all
// before.
@Composable
private fun ChoicesHeading(
    title: String,
    chosen: Int,
    total: Int,
    words: ChoiceWords,
    onChooseAll: (every: Boolean) -> Unit,
) {
    val everyChosen = total > 0 && chosen == total
    SectionHeading(
        title = title,
        note = when {
            chosen == 0 -> SectionNote(stringResource(R.string.report_filter_pick_at_least_one), needed = true)
            total == 1 -> SectionNote(stringResource(words.only))
            everyChosen -> SectionNote(pluralStringResource(words.all, total, total))
            else -> SectionNote(pluralStringResource(words.some, total, chosen, total))
        },
        action = if (total > 0) {
            {
                Pill(
                    text = stringResource(if (everyChosen) R.string.clear_all else R.string.select_all),
                    onClick = { onChooseAll(!everyChosen) },
                )
            }
        } else {
            null
        },
    )
}

// How a list's count reads: its only item, all of them, and some of all.
private class ChoiceWords(
    @StringRes val only: Int,
    @PluralsRes val all: Int,
    @PluralsRes val some: Int,
)

private val AccountWords = ChoiceWords(
    only = R.string.report_filter_only_account,
    all = R.plurals.report_filter_all_accounts,
    some = R.plurals.report_filter_accounts_of,
)

private val CategoryWords = ChoiceWords(
    only = R.string.report_filter_only_category,
    all = R.plurals.report_filter_all_categories,
    some = R.plurals.report_filter_categories_of,
)
