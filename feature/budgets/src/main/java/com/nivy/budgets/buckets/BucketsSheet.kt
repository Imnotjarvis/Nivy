package com.nivy.budgets.buckets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.budgets.BudgetScreenEvent
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.theme.components.SegmentedTrack
import com.nivy.wallet.ui.theme.modal.ModalSave
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountAndCode
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth
import java.util.UUID

/**
 * The sheet that sets the buckets, open while [id] isn't null, a new one each time it opens: the
 * salary and what's set aside are set on a draft that starts from what's saved, the fixed [salary]
 * or, [fromIncome], each month's income, [split]'s; the bills and investments are [split]'s, and the
 * spending money left follows the draft. Then the month what a month doesn't spend carries over
 * from, [carrySince], or none, picked in place under its line. Nothing is saved until Save, which
 * sends [onSave] the draft; closing otherwise drops it. It scrolls by [scrollState]; it opens with
 * the picker open on [pickerYear] when that's given, as a tap on the month opens it.
 */
@Composable
internal fun BoxWithConstraintsScope.BucketsSheet(
    id: UUID?,
    split: MonthSplit?,
    setAsideShare: Double?,
    salary: Double,
    fromIncome: Boolean,
    carrySince: YearMonth?,
    firstMonth: YearMonth?,
    currency: String,
    dismiss: () -> Unit,
    onSave: (BudgetScreenEvent.OnSaveBuckets) -> Unit,
    scrollState: ScrollState = remember(dialogOpening(visible = id != null)) { ScrollState(0) },
    pickerYear: Int? = null,
) {
    // Closing clears the id: the sheet keeps its draft while it fades out.
    val shown = dialogData(id)
    // What the salary and what's set aside are while nobody types them, which the sheet hides while the
    // app hides its amounts: what it opened with, also once Save has changed what's saved.
    var untyped by remember(shown) {
        mutableStateOf(
            BucketsDraft(
                salary = salary,
                amount = split?.setAside ?: 0.0,
                share = setAsideShare,
                fromIncome = fromIncome,
                income = split?.income ?: 0.0,
                carrySince = carrySince,
            )
        )
    }
    var draft by remember(shown) { mutableStateOf(untyped) }
    var pad by remember(shown) { mutableStateOf<PadField?>(null) }
    // The pad keeps what's typed in it by its id: a new one each time it opens, or the form changes.
    var padId by remember(shown) { mutableStateOf(UUID.randomUUID()) }
    val openPad: (PadField) -> Unit = {
        pad = it
        padId = UUID.randomUUID()
    }

    NivyModal(
        visible = id != null,
        dismiss = dismiss,
        scrollState = scrollState,
        primaryAction = {
            ModalSave(modifier = Modifier.testTag("buckets_save")) {
                onSave(draft.save())
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.buckets_title))
        Spacer(Modifier.height(4.dp))
        LegendText(stringResource(R.string.buckets_caption), Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(24.dp))
        SalaryLines(draft, untyped, currency, onDraft = { draft = it }) { openPad(PadField.Salary) }
        Spacer(Modifier.height(24.dp))
        BucketLines(split, draft, untyped, currency) { openPad(PadField.SetAside) }
        Spacer(Modifier.height(24.dp))
        DraftSplitBar(split, draft, untyped, currency)
        CarryOverSection(
            shown = shown,
            picked = draft.carrySince,
            saved = carrySince,
            firstMonth = firstMonth,
            scrollState = scrollState,
            pickerYear = pickerYear,
        ) { draft = draft.copy(carrySince = it) }
        Spacer(Modifier.height(24.dp))
    }

    DraftPad(
        id = padId,
        field = pad,
        draft = draft,
        currency = currency,
        dismiss = { pad = null },
        onSwitch = {
            untyped = draft.untypedOnceSwitched(untyped, currency)
            draft = draft.switched()
            padId = UUID.randomUUID()
        },
        onDraft = { draft = it },
    )
}

/** What the amount pad sets: the salary, or what's set aside. */
private enum class PadField { Salary, SetAside }

// The salary, typed while it's fixed, or the month's income, which is what it is; under it, the
// switch between the two. A tap on a fixed salary opens the pad, [onType]. An [untyped] one can be hidden.
@Composable
private fun SalaryLines(
    draft: BucketsDraft,
    untyped: BucketsDraft,
    currency: String,
    onDraft: (BucketsDraft) -> Unit,
    onType: () -> Unit,
) {
    EditRow(
        name = stringResource(R.string.buckets_salary),
        counts = stringResource(
            if (draft.fromIncome) R.string.buckets_salary_income_note else R.string.buckets_salary_note
        ),
        value = draft.salaryText(untyped, currency),
        under = null,
        dot = null,
        onClick = onType.takeUnless { draft.fromIncome },
    )
    Spacer(Modifier.height(12.dp))
    SegmentedTrack(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .testTag("buckets_salary_kind"),
        labels = listOf(
            stringResource(R.string.buckets_salary_from_income),
            stringResource(R.string.buckets_salary_fixed),
        ),
        selected = if (draft.fromIncome) 0 else 1,
    ) { onDraft(draft.copy(fromIncome = it == 0)) }
}

// The four buckets, a line each, 16 dp apart: [split]'s bills and investments, what's set aside,
// which a tap types, [onSetAside], and the spending money they leave of the [draft]'s salary. Each
// has its amount on top and its share of the salary under it, to a tenth, as the month's split
// writes it, unless the shares would tell a hidden amount ([hidesShares]). What's set aside can be hidden
// while it's [untyped], and the other three always, as they're worked out from the month's own figures.
@Composable
private fun BucketLines(
    split: MonthSplit?,
    draft: BucketsDraft,
    untyped: BucketsDraft,
    currency: String,
    onSetAside: () -> Unit,
) {
    val bills = split?.bills?.total ?: 0.0
    val investments = split?.investments?.total ?: 0.0
    val tenths = draft.shareTenths(bills, investments).takeUnless { draft.hidesShares(untyped, currency) }
    val shares = Bucket.entries.associateWith { bucket -> tenths?.get(bucket.ordinal)?.let(::percentTenths) }
    EditRow(
        name = bucketName(Bucket.Bills),
        counts = stringResource(R.string.buckets_bills_note),
        value = amountAndCode(bills, currency, AmountKind.Spending),
        under = shares[Bucket.Bills],
        dot = bucketColor(Bucket.Bills),
    )
    Spacer(Modifier.height(16.dp))
    EditRow(
        name = bucketName(Bucket.Investments),
        counts = stringResource(R.string.buckets_investments_note),
        value = amountAndCode(investments, currency, AmountKind.Spending),
        under = shares[Bucket.Investments],
        dot = bucketColor(Bucket.Investments),
    )
    Spacer(Modifier.height(16.dp))
    // What's set aside is typed as an amount or a share: the amount on top, as the other lines have
    // theirs, and the share under it, as typed, the field when it's set as one.
    val share = draft.share
    EditRow(
        name = bucketName(Bucket.SetAside),
        counts = stringResource(R.string.buckets_set_aside_note, currency),
        value = draft.setAsideText(untyped, currency),
        under = share?.let { if (draft.hidesShare(untyped)) HiddenAmount else percent(it) } ?: shares[Bucket.SetAside],
        dot = bucketColor(Bucket.SetAside),
        fieldUnder = share != null,
        onClick = onSetAside,
    )
    Spacer(Modifier.height(16.dp))
    EditRow(
        name = bucketName(Bucket.SpendingMoney),
        counts = stringResource(R.string.buckets_spending_money_note),
        value = amountAndCode(draft.free(bills, investments), currency, AmountKind.Flow),
        under = shares[Bucket.SpendingMoney],
        dot = bucketColor(Bucket.SpendingMoney),
    )
}

// The Carry over line, the month [picked] or Off in its field, and under it, in the sheet, the
// picker the field opens in place, open from the start on [pickerYear] when that's given. A month,
// or Off, picked goes to [onPick] and closes the picker, as a tap on the field does.
@Composable
private fun ColumnScope.CarryOverSection(
    shown: UUID?,
    picked: YearMonth?,
    saved: YearMonth?,
    firstMonth: YearMonth?,
    scrollState: ScrollState,
    pickerYear: Int?,
    onPick: (YearMonth?) -> Unit,
) {
    // The months to carry over from as they are when the sheet opens, a new [shown] each time, with
    // the month [saved] and those from the [firstMonth]. The picker opens on the year of the month
    // picked by then, or the running one's.
    val running = runningMonth(LocalPeriodState.current.startDayOfMonth, LocalTimeProvider.current)
    val choices = remember(shown) { carryChoices(running, saved, firstMonth) }
    var open by remember(shown) { mutableStateOf(pickerYear != null) }
    var year by remember(shown) { mutableIntStateOf(pickerYear ?: choices.openYear(saved)) }
    // Opening, the sheet, scrolled by [scrollState], follows the picker down as it unfolds, so that
    // all of it comes into sight.
    LaunchedEffect(open, scrollState) {
        if (open) {
            withTimeoutOrNull(FollowOpening) {
                snapshotFlow { scrollState.maxValue }.collect { scrollState.scrollTo(it) }
            }
        }
    }
    CarryOverRow(
        value = picked?.let { monthLabel(it) } ?: stringResource(R.string.buckets_carry_off),
        open = open,
    ) {
        if (!open) year = choices.openYear(picked)
        open = !open
    }
    AnimatedVisibility(visible = open, enter = openInPlace(), exit = closeInPlace()) {
        CarryOverPicker(
            choices = choices,
            picked = picked,
            year = year,
            onYear = { year = it },
            onPick = {
                onPick(it)
                open = false
            },
        )
    }
}

// The amount pad over the sheet, open while [field] isn't null, a new [id] each time it opens: the
// salary, or what's set aside in the form it's set in, the currency or a share in percent, which its
// header switches between, [onSwitch]. What's entered changes the [draft], through [onDraft].
@Composable
private fun BoxWithConstraintsScope.DraftPad(
    id: UUID,
    field: PadField?,
    draft: BucketsDraft,
    currency: String,
    dismiss: () -> Unit,
    onSwitch: () -> Unit,
    onDraft: (BucketsDraft) -> Unit,
) {
    // Closing clears the field: the pad keeps it while it fades out.
    val shown = dialogData(field)
    val asShare = shown == PadField.SetAside && draft.share != null
    AmountModal(
        id = id,
        visible = field != null,
        title = when (shown) {
            PadField.Salary -> stringResource(R.string.buckets_salary)
            PadField.SetAside -> bucketName(Bucket.SetAside)
            null -> ""
        },
        currency = if (asShare) "" else currency,
        initialAmount = if (shown == PadField.SetAside) draft.padValue else draft.salary,
        dismiss = dismiss,
        decimalCountMax = if (asShare) 0 else 2,
        header = {
            if (shown == PadField.SetAside) {
                Spacer(Modifier.height(16.dp))
                SegmentedTrack(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    labels = listOf(currency, Percent),
                    selected = if (asShare) 1 else 0,
                ) { side -> if ((side == 1) != asShare) onSwitch() }
            }
        },
    ) { value ->
        onDraft(if (shown == PadField.SetAside) draft.withPadValue(value) else draft.copy(salary = value))
    }
}

// A line of the sheet: a bucket's color and name over what it counts, and its amount over its share,
// or the share a set aside is typed as: the name level with the amount, and what it counts with the
// share, whichever has a field around it. With [onClick] one of them is a field to tap and change: the
// amount, or the share under it, [fieldUnder]; without, both are worked out.
@Composable
private fun EditRow(
    name: String,
    counts: String,
    value: String,
    under: String?,
    dot: Color?,
    fieldUnder: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        Row {
            if (dot != null) {
                Box(
                    Modifier
                        // Standing on the name's first line, it's halfway up its letters.
                        .alignBy { it.measuredHeight }
                        .size(DotSize)
                        .background(dot, CircleShape)
                )
                Spacer(Modifier.width(DotGap))
            }
            val words = Modifier.weight(1f).alignByBaseline()
            if (under == null) NameOverNote(name, counts, words) else Text(name, words, style = nameStyle())
            Spacer(Modifier.width(12.dp))
            Field(value, Modifier.alignByBaseline(), onClick = onClick.takeUnless { fieldUnder })
        }
        if (under != null) {
            Spacer(Modifier.height(4.dp))
            // Under the name, past the dot.
            Row(modifier = Modifier.padding(start = if (dot != null) DotSize + DotGap else 0.dp)) {
                Text(modifier = Modifier.weight(1f).alignByBaseline(), text = counts, style = noteStyle())
                Spacer(Modifier.width(12.dp))
                if (fieldUnder && onClick != null) {
                    ShareField(under, Modifier.alignByBaseline(), onClick)
                } else {
                    Text(
                        modifier = Modifier
                            .alignByBaseline()
                            .padding(end = FieldPadding),
                        text = under,
                        maxLines = 1,
                        style = noteStyle(),
                    )
                }
            }
        }
    }
}

// An amount at a line's end. With [onClick], a field: a pill to tap, outlined softly, or in the
// accent while what it opens is [open], found by [tag]; without, the same amount, worked out, ending
// where a field's does. It has no pill to leave room for: the name beside it has the room at its start,
// and there's none over and under it.
@Composable
private fun Field(
    value: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    open: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val field = if (onClick != null) {
        Modifier
            .thenIf(tag != null) { testTag(tag.orEmpty()) }
            .clip(PillShape)
            .outline(2.dp, if (open) Nivy else MaterialTheme.colorScheme.surfaceVariant, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Text(
        modifier = modifier
            .then(field)
            .padding(start = if (onClick != null) FieldPadding else 0.dp, end = FieldPadding)
            .padding(vertical = if (onClick != null) 8.dp else 0.dp),
        text = value,
        maxLines = 1,
        style = MaterialTheme.typography.numberBodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

// The share what's set aside is typed as, under its amount: a small field, outlined as the others
// are, in the size of the shares under the other lines' amounts.
@Composable
private fun ShareField(share: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        modifier = modifier
            .clip(PillShape)
            .outline(SoftOutline, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = FieldPadding, vertical = 6.dp),
        text = share,
        maxLines = 1,
        style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface),
    )
}

// The Carry over line: its name over its note, and the month carried over from, or Off, level with the
// name, in a field that opens the picker under the line and closes it again. Where the name, on one
// line, and the note, on two at most, don't fit beside the field, as on a narrow phone with a month of
// another year, the field goes under the note, at the line's start: the note is never cut.
@Composable
private fun CarryOverRow(value: String, open: Boolean, onClick: () -> Unit) {
    val name = stringResource(R.string.buckets_carry_over)
    val note = stringResource(R.string.buckets_carry_over_note)
    val nameStyle = nameStyle()
    val noteStyle = noteStyle()
    val measurer = rememberTextMeasurer()
    Layout(
        modifier = Modifier.padding(horizontal = 24.dp),
        content = {
            NameOverNote(name = name, note = note)
            Field(value, tag = "buckets_carry_over", open = open, onClick = onClick)
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val field = measurables[1].measure(Constraints())
        val room = width - field.width - FieldGap.roundToPx()
        val beside = room > 0 &&
            measurer.measure(name, nameStyle, constraints = Constraints(maxWidth = room)).lineCount == 1 &&
            measurer.measure(note, noteStyle, constraints = Constraints(maxWidth = room)).lineCount <= NoteLines
        if (beside) {
            val text = measurables[0].measure(Constraints(maxWidth = room))
            val textTop = field[FirstBaseline] - text[FirstBaseline]
            layout(width, maxOf(textTop + text.height, field.height)) {
                text.placeRelative(0, textTop)
                field.placeRelative(width - field.width, 0)
            }
        } else {
            val text = measurables[0].measure(Constraints(maxWidth = width))
            val top = text.height + FieldUnder.roundToPx()
            layout(width, top + field.height) {
                text.placeRelative(0, 0)
                field.placeRelative(0, top)
            }
        }
    }
}

// A line's name over what it says of it, in the sheet's words: on a narrow phone the name and the
// note take more lines rather than losing their ends.
@Composable
private fun NameOverNote(name: String, note: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = name, style = nameStyle())
        Spacer(Modifier.height(4.dp))
        Text(text = note, style = noteStyle())
    }
}

@Composable
@ReadOnlyComposable
private fun nameStyle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(
    color = MaterialTheme.colorScheme.onSurface,
    fontWeight = FontWeight.ExtraBold,
)

@Composable
@ReadOnlyComposable
private fun noteStyle(): TextStyle = MaterialTheme.typography.labelMedium.copy(color = Gray)

private const val Percent = "%"

private val DotSize = 12.dp
private val DotGap = 12.dp

// A field's room around its amount, and the room between a line's words and its field, beside or under them.
private val FieldPadding = 14.dp
private val FieldGap = 12.dp
private val FieldUnder = 8.dp

// The lines Carry over's note takes at most beside its field.
private const val NoteLines = 2

// How long the sheet follows the picker down as it opens: the opening, and a frame or two after.
private const val FollowOpening = 400L
