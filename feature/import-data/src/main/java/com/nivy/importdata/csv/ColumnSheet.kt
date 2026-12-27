package com.nivy.importdata.csv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.importdata.csv.domain.dividedByTen
import com.nivy.importdata.csv.domain.multipliedByTen
import com.nivy.ui.R
import com.nivy.wallet.ui.component.GreyText
import com.nivy.wallet.ui.edit.core.ChipFrame
import com.nivy.wallet.ui.edit.core.ChipPart
import com.nivy.wallet.ui.edit.core.ChipStyle
import com.nivy.wallet.ui.theme.components.ChoiceChip
import com.nivy.wallet.ui.theme.components.ChoiceRow
import com.nivy.wallet.ui.theme.components.ListItemFlowRow
import com.nivy.wallet.ui.theme.components.NivyNameTextField
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData

/**
 * The sheet that chooses the column of a [field], one of the page's [fields], null while it's closed: the
 * file's [columns], each with its first value, after "None" where the field can do without. A field that's
 * read only one way takes a tap and closes. An amount, a date and a type also say how they're read, and
 * wait for Done: × leaves them as they were.
 */
@Composable
internal fun BoxWithConstraintsScope.ColumnSheet(
    field: MappedField?,
    fields: List<MappedField>,
    csv: List<CSVRow>,
    columns: List<FileColumn>,
    onEvent: (CSVEvent) -> Unit,
    dismiss: () -> Unit,
) {
    // Made as the sheet opens, from the field as it is then, and kept while it fades out.
    val opening = dialogData(remember(field?.field) { field?.let { Opening(it.draft()) } })
    var draft by remember(opening) { mutableStateOf(opening?.draft) }
    val apply = {
        draft?.events()?.forEach(onEvent)
        dismiss()
    }

    NivyModal(
        visible = field != null,
        dismiss = dismiss,
        primaryAction = {
            draft?.takeIf { it.field.asksHow }?.let { ModalDone(enabled = it.ready, onClick = apply) }
        },
    ) {
        key(opening) {
            draft?.let { shown ->
                Columns(shown, columns) {
                    draft = it
                    if (!it.field.asksHow) apply()
                }
                HowItsRead(shown, fields, csv) { draft = it }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** A sheet as it opens, another each time: what it starts from. */
private class Opening(val draft: ColumnDraft)

/** Whether the field's sheet asks how its column is read too, and so waits for Done. */
private val CSVField.asksHow: Boolean
    get() = this in setOf(CSVField.Amount, CSVField.ToAmount, CSVField.Date, CSVField.Type)

@Composable
private fun Columns(draft: ColumnDraft, columns: List<FileColumn>, onChoose: (ColumnDraft) -> Unit) {
    Spacer(Modifier.height(32.dp))
    ModalTitle(text = stringResource(draft.field.title))
    draft.field.help?.let {
        Spacer(Modifier.height(4.dp))
        GreyText(text = stringResource(it), modifier = Modifier.padding(horizontal = 24.dp))
    }
    Spacer(Modifier.height(16.dp))

    if (!draft.field.needed) {
        ChoiceRow(text = stringResource(R.string.csv_none), chosen = draft.index == NoColumn) {
            onChoose(draft.copy(index = NoColumn, name = ""))
        }
    }
    columns.forEach { column ->
        ChoiceRow(
            text = columnName(column.name, column.index),
            // By its place: two columns can have the same name.
            chosen = column.index == draft.index,
            sample = column.sample,
        ) {
            onChoose(draft.copy(index = column.index, name = column.name))
        }
    }
}

@Composable
private fun HowItsRead(
    draft: ColumnDraft,
    fields: List<MappedField>,
    csv: List<CSVRow>,
    onChange: (ColumnDraft) -> Unit,
) {
    when (draft.field) {
        CSVField.Amount, CSVField.ToAmount -> DecimalPoint(draft, fields, csv, onChange)
        CSVField.Date -> WhichFirst(draft.dateOrder) { onChange(draft.copy(dateOrder = it)) }
        CSVField.Type -> OwnWords(draft.words) { onChange(draft.copy(words = it)) }
        else -> Unit
    }
}

/** Moves an amount's decimal point, once there's one to read: what the file writes, and what that's read as. */
@Composable
private fun DecimalPoint(
    draft: ColumnDraft,
    fields: List<MappedField>,
    csv: List<CSVRow>,
    onChange: (ColumnDraft) -> Unit,
) {
    val read = remember(csv, fields, draft.index, draft.multiplier) { draft.readAmount(csv, fields) } ?: return
    SheetSection(
        title = stringResource(R.string.csv_amount_move_point),
        note = stringResource(R.string.csv_read_as, read.written, amountText(read.amount)),
    )
    ListItemFlowRow {
        OfferChip("÷ 10") { onChange(draft.copy(multiplier = dividedByTen(draft.multiplier))) }
        OfferChip("× 10") { onChange(draft.copy(multiplier = multipliedByTen(draft.multiplier))) }
    }
}

@Composable
private fun WhichFirst(first: DateMetadata, onChange: (DateMetadata) -> Unit) {
    SheetSection(title = stringResource(R.string.csv_date_which_first))
    ListItemFlowRow {
        ChoiceChip(stringResource(R.string.csv_date_day), chosen = first == DateMetadata.DateFirst) {
            onChange(DateMetadata.DateFirst)
        }
        ChoiceChip(stringResource(R.string.csv_date_month), chosen = first == DateMetadata.MonthFirst) {
            onChange(DateMetadata.MonthFirst)
        }
    }
}

/** The words a file has for the three types, where they aren't the app's own. */
@Composable
private fun OwnWords(words: TrnTypeMetadata, onChange: (TrnTypeMetadata) -> Unit) {
    SheetSection(
        title = stringResource(R.string.csv_type_words),
        note = stringResource(R.string.csv_type_words_note),
    )
    WordField(stringResource(R.string.income), words.income) { onChange(words.copy(income = it)) }
    Spacer(Modifier.height(16.dp))
    WordField(stringResource(R.string.expense), words.expense) { onChange(words.copy(expense = it)) }
    Spacer(Modifier.height(16.dp))
    WordField(stringResource(R.string.transfer), words.transfer.orEmpty(), last = true) {
        onChange(words.copy(transfer = it))
    }
}

@Composable
private fun WordField(type: String, word: String, last: Boolean = false, onChange: (String) -> Unit) {
    var typed by remember { mutableStateOf(selectEndTextFieldValue(word)) }
    GreyText(text = type, modifier = Modifier.padding(horizontal = 24.dp))
    Spacer(Modifier.height(4.dp))
    NivyNameTextField(
        modifier = Modifier.padding(horizontal = 24.dp),
        value = typed,
        hint = null,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
    ) {
        typed = it
        onChange(it.text)
    }
}

/** A sheet's second section, 24 dp under the columns, with a grey [note] on what it does. */
@Composable
private fun SheetSection(title: String, note: String? = null) {
    Spacer(Modifier.height(24.dp))
    SectionTitle(text = title, modifier = Modifier.padding(horizontal = 24.dp))
    if (note != null) {
        Spacer(Modifier.height(4.dp))
        GreyText(text = note, modifier = Modifier.padding(horizontal = 24.dp))
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun OfferChip(text: String, onClick: () -> Unit) {
    ChipFrame(filled = false) {
        ChipPart(
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            text = text,
            icon = null,
            style = ChipStyle.Offer,
        )
    }
}
