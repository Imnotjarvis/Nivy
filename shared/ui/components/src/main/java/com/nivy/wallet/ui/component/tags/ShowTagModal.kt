package com.nivy.wallet.ui.component.tags

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.repository.mapper.TagMapper.Companion.createNewTagId
import com.nivy.wallet.ui.SearchInput
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChoiceChip
import com.nivy.wallet.ui.theme.components.WrapContentRow
import kotlinx.collections.immutable.ImmutableList
import java.util.UUID
import androidx.compose.runtime.LaunchedEffect

@ExperimentalFoundationApi
@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.ShowTagModal(
    onDismiss: () -> Unit,
    allTagList: ImmutableList<Tag>,
    selectedTagList: ImmutableList<TagId>,
    onTagSelected: (Tag) -> Unit,
    onTagDeSelected: (Tag) -> Unit,
    modifier: Modifier = Modifier,
    id: UUID = UUID.randomUUID(),
    visible: Boolean = false,
    selectOnlyMode: Boolean = false,
    // Off only where a keyboard can't show: the screenshot tests.
    focusSearch: Boolean = true,
    // Not in selectOnlyMode, which only picks from the tags there are.
    onTagAdd: (String) -> Unit = {},
    onTagEdit: (oldTag: Tag, newTag: Tag) -> Unit = { _, _ -> },
    onTagDelete: (Tag) -> Unit = {},
    onTagSearch: (String) -> Unit
) {
    // The search narrows the list its caller keeps: closed, the dialog leaves it whole for the next time.
    val close = {
        onDismiss()
        onTagSearch("")
    }

    var showTagAddModal by remember {
        mutableStateOf(false)
    }

    var deleteTagModalVisible by remember {
        mutableStateOf(false)
    }

    var selectedTag by remember {
        mutableStateOf<Tag?>(null)
    }

    var selectedTagId by remember(selectedTag) {
        mutableStateOf(selectedTag?.id ?: createNewTagId())
    }

    var searchQueryTextFieldValue by remember(dialogOpening(visible)) {
        mutableStateOf(selectEndTextFieldValue(""))
    }
    // Closing makes the list whole again: the dialog keeps showing what the search left of it.
    val shownTags = dialogData(allTagList, visible)

    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        dismiss = close,
        primaryAction = {
            ModalDone(onClick = close)
        },
        scrollState = null
    ) {
        HideKeyboard()

        Spacer(Modifier.height(32.dp))

        ModalTitle(text = stringResource(R.string.tags))

        Spacer(Modifier.height(24.dp))

        SearchInput(
            searchQueryTextFieldValue = searchQueryTextFieldValue,
            hint = stringResource(id = R.string.search_tags),
            focus = focusSearch,
            onSetSearchQueryTextField = {
                searchQueryTextFieldValue = it
                onTagSearch(it.text)
            }
        )

        Spacer(Modifier.height(24.dp))

        TagList(
            transactionTags = shownTags,
            selectedTagList = selectedTagList,
            selectOnlyMode = selectOnlyMode,
            onAddNewTag = {
                showTagAddModal = true
            },
            onTagSelected = {
                onTagSelected(it)
            },
            onTagDeSelected = {
                onTagDeSelected(it)
            },
            onTagLongClick = {
                if (!selectOnlyMode) {
                    selectedTag = it
                    showTagAddModal = true
                }
            }
        )
    }

    val view = LocalView.current

    AddOrEditTagModal(
        id = selectedTagId,
        initialTag = selectedTag,
        visible = showTagAddModal,
        onDismiss = {
            showTagAddModal = false
            selectedTag = null
        },
        onTagAdd = {
            onTagAdd(it)
            selectedTag = null
            selectedTagId = createNewTagId()
        },
        onTagDelete = {
            deleteTagModalVisible = true
            hideKeyboard(view)
        },
        onTagEdit = { oldTag, newTag ->
            onTagEdit(oldTag, newTag)
        }
    )

    DeleteModal(
        visible = deleteTagModalVisible,
        title = stringResource(R.string.confirm_deletion),
        description = "Are you sure you want to delete the following tag:\t'${selectedTag?.name?.value}' ?",
        dismiss = { deleteTagModalVisible = false }
    ) {
        if (selectedTag != null) {
            deleteTagModalVisible = false
            onTagDelete(selectedTag!!)
            showTagAddModal = false
            selectedTag = null
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Suppress("ParameterNaming")
@Composable
private fun ColumnScope.TagList(
    transactionTags: ImmutableList<Tag>,
    onAddNewTag: () -> Unit,
    selectedTagList: ImmutableList<TagId>,
    selectOnlyMode: Boolean,
    onTagSelected: (Tag) -> Unit = {},
    onTagDeSelected: (Tag) -> Unit = {},
    onTagLongClick: (Tag) -> Unit = {}
) {
    val tagListWithAddNewTag: List<Any> = remember(transactionTags, selectOnlyMode) {
        if (selectOnlyMode) transactionTags else transactionTags + listOf(AddNewTag())
    }

    WrapContentRow(
        modifier = Modifier
            .padding(horizontal = 16.dp),
        horizontalMarginBetweenItems = 12.dp,
        verticalMarginBetweenRows = 12.dp,
        items = tagListWithAddNewTag
    ) {
        when (it) {
            is Tag -> {
                ExistingTag(
                    tag = it,
                    selected = selectedTagList.contains(it.id),
                    onClick = { onTagSelected(it) },
                    onLongClick = { onTagLongClick(it) },
                    onDeselect = {
                        onTagDeSelected(it)
                    }
                )
            }

            is AddNewTag -> {
                AddNewTagButton(onClick = onAddNewTag)
            }
        }
    }
}

@ExperimentalFoundationApi
@Composable
private fun ExistingTag(
    tag: Tag,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeselect: () -> Unit,
) {
    ChoiceChip(
        text = "#${tag.name.value}",
        chosen = selected,
        // More than one can be chosen.
        role = Role.Checkbox,
        onLongClick = onLongClick,
        onClick = if (selected) onDeselect else onClick,
    )
}

@Composable
private fun HideKeyboard() {
    val view = LocalView.current
    LaunchedEffect(Unit) { hideKeyboard(view) }
}

/** A new tag, offered after the tags as an outlined chip, as the category dialog does. */
@Composable
private fun AddNewTagButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    EditorChip(
        modifier = modifier,
        text = stringResource(R.string.add_new),
        icon = R.drawable.ic_plus,
        set = false,
        onClick = onClick,
    )
}

private class AddNewTag
