package com.nivy.reports

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.tags.ShowTagModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.ModalPositiveButton
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.retainState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.util.UUID

/**
 * The report's filter, a sheet that rises over the page: what the report keeps, a section each,
 * with Apply filter at its foot, which only a complete filter can do. It opens on the page's
 * filter, or on where a new one starts, each time; × closes it, the page's filter as it was. The
 * period, the amounts, the keywords and the tags each open a dialog of their own over it.
 */
@Composable
internal fun BoxWithConstraintsScope.FilterSheet(
    visible: Boolean,

    baseCurrency: String,
    accounts: List<Account>,
    categories: List<Category>,
    allTags: ImmutableList<Tag>,

    filter: ReportFilter?,
    onClose: () -> Unit,
    onSetFilter: (ReportFilter?) -> Unit,
    onTagSearch: (String) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    // A new id each time the sheet opens, kept as it closes: it starts again from the page's
    // filter, and shows what it showed while it goes.
    val sheetId = dialogOpening(visible)
    // A new filter starts from everything: every type, account and category, in this month as the
    // app counts it, from the month's start day. It applies at once; one only narrows it. Android
    // recreating the page gives it another clock, which doesn't make the filter start again.
    val periodState = LocalPeriodState.current
    val timeProvider = LocalTimeProvider.current
    val startingFilter = retain(sheetId, accounts, categories, periodState.startDayOfMonth) {
        ReportFilter.everything(
            accounts = accounts,
            categories = categories,
            period = TimePeriod.currentMonth(periodState.startDayOfMonth, timeProvider),
        )
    }
    val pageFilter = dialogData(filter, visible)
    var localFilter by retainState(sheetId, pageFilter, startingFilter) { pageFilter ?: startingFilter }
    val setLocalFilter = { newFilter: ReportFilter -> localFilter = newFilter }

    var choosePeriodModal: ChoosePeriodModalData? by remember {
        mutableStateOf(null)
    }
    var minAmountModalShown by retainState { false }
    var maxAmountModalShown by retainState { false }
    var includeKeywordModalShown by remember { mutableStateOf(false) }
    var excludeKeywordModalShown by remember { mutableStateOf(false) }
    var includedTagModalVisible by remember { mutableStateOf(false) }
    var excludedTagModalVisible by remember { mutableStateOf(false) }
    val tags = rememberTagsById(allTags)

    NivyModal(
        visible = visible,
        dismiss = onClose,
        scrollState = scrollState,
        primaryAction = {
            // An incomplete filter would be dropped as it's applied: it can't be until it's complete.
            ModalPositiveButton(
                text = stringResource(R.string.apply_filter),
                iconStart = R.drawable.ic_filter,
                enabled = localFilter.validate(),
            ) {
                onSetFilter(localFilter)
                onClose()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))

        FilterTitle(
            // Only where it would change something: the page has a report, or the sheet isn't
            // where a new filter starts.
            canClear = pageFilter != null || localFilter != startingFilter,
            onClear = {
                // The sheet goes back to where a new filter starts, and the page to no report.
                localFilter = startingFilter
                onSetFilter(null)
            },
        )

        Spacer(Modifier.height(24.dp))

        TypeSection(
            filter = localFilter,
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(SectionsApart))

        PeriodSection(
            period = localFilter.period,
            onChoosePeriod = {
                choosePeriodModal = ChoosePeriodModalData(
                    period = localFilter.period ?: periodState.selected
                )
            },
        )

        Spacer(Modifier.height(SectionsApart))

        AccountsSection(
            all = accounts,
            filter = localFilter,
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(SectionsApart))

        CategoriesSection(
            all = categories,
            filter = localFilter,
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(SectionsApart))

        AmountSection(
            baseCurrency = baseCurrency,
            filter = localFilter,
            opened = pageFilter,
            onEditMinimum = { minAmountModalShown = true },
            onEditMaximum = { maxAmountModalShown = true },
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(SectionsApart))

        KeywordsSection(
            filter = localFilter,
            onAddWith = { includeKeywordModalShown = true },
            onAddWithout = { excludeKeywordModalShown = true },
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(SectionsApart))

        TagsSection(
            filter = localFilter,
            tags = tags,
            onAddIncludedTag = { includedTagModalVisible = true },
            onAddExcludedTag = { excludedTagModalVisible = true },
            onSetFilter = setLocalFilter,
        )

        Spacer(Modifier.height(24.dp))
    }

    // The filter's own period: the app's screens keep theirs.
    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = { choosePeriodModal = null },
    ) { selectedPeriod -> localFilter = localFilter.copy(period = selectedPeriod) }

    // 0 clears a bound, as its × does.
    AmountModal(
        id = retain(sheetId, localFilter.minAmount) { UUID.randomUUID() },
        visible = minAmountModalShown,
        title = stringResource(R.string.report_filter_minimum),
        currency = baseCurrency,
        initialAmount = localFilter.minAmount?.takeIf { it > 0 },
        dismiss = { minAmountModalShown = false },
    ) { amount -> localFilter = localFilter.copy(minAmount = amount.takeIf { it > 0 }) }

    AmountModal(
        id = retain(sheetId, localFilter.maxAmount) { UUID.randomUUID() },
        visible = maxAmountModalShown,
        title = stringResource(R.string.report_filter_maximum),
        currency = baseCurrency,
        initialAmount = localFilter.maxAmount?.takeIf { it > 0 },
        dismiss = { maxAmountModalShown = false },
    ) { amount -> localFilter = localFilter.copy(maxAmount = amount.takeIf { it > 0 }) }

    AddKeywordModal(visible = includeKeywordModalShown, dismiss = { includeKeywordModalShown = false }) { keyword ->
        localFilter = localFilter.copy(includeKeywords = (localFilter.includeKeywords + keyword).distinct())
    }

    AddKeywordModal(visible = excludeKeywordModalShown, dismiss = { excludeKeywordModalShown = false }) { keyword ->
        localFilter = localFilter.copy(excludeKeywords = (localFilter.excludeKeywords + keyword).distinct())
    }

    ShowTagModal(
        visible = includedTagModalVisible,
        selectOnlyMode = true,
        onDismiss = { includedTagModalVisible = false },
        allTagList = allTags,
        selectedTagList = localFilter.includedTags.toImmutableList(),
        onTagSelected = { localFilter = localFilter.copy(includedTags = localFilter.includedTags + it.id) },
        onTagDeSelected = { localFilter = localFilter.copy(includedTags = localFilter.includedTags - it.id) },
        onTagSearch = onTagSearch,
    )

    ShowTagModal(
        visible = excludedTagModalVisible,
        selectOnlyMode = true,
        onDismiss = { excludedTagModalVisible = false },
        allTagList = allTags,
        selectedTagList = localFilter.excludedTags.toImmutableList(),
        onTagSelected = { localFilter = localFilter.copy(excludedTags = localFilter.excludedTags + it.id) },
        onTagDeSelected = { localFilter = localFilter.copy(excludedTags = localFilter.excludedTags - it.id) },
        onTagSearch = onTagSearch,
    )
}

// The sheet's title, and at the row's end Clear filter, when clearing would change something.
@Composable
private fun FilterTitle(canClear: Boolean, onClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModalTitle(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.filter),
        )

        if (canClear) {
            Pill(text = stringResource(R.string.clean_filter), onClick = onClear)

            Spacer(Modifier.width(24.dp))
        }
    }
}

// The tags by id. The picker's search narrows allTags while it's open: a tag the filter has keeps
// the name it was last seen with, rather than leaving its group until the search is cleared.
@Composable
private fun rememberTagsById(allTags: List<Tag>): Map<TagId, Tag> {
    val seen = remember { HashMap<TagId, Tag>() }
    return remember(allTags) {
        allTags.forEach { seen[it.id] = it }
        seen.toMap()
    }
}
