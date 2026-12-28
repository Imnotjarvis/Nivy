package com.nivy.wallet.ui.component

import androidx.annotation.DrawableRes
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.countedInStats
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.glass.glass
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.shapes.outline
import com.nivy.design.system.typography.numberTitleLarge
import com.nivy.ui.R
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.transaction.totalKind
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.formatGainPercent
import com.nivy.wallet.utils.plusSign
import com.nivy.wallet.utils.unbroken

/**
 * The income and expense tiles, as Home has them: each one's glyph and label in grey, its total
 * with its code, and how many transactions it counts, in grey; with [hasAddButtons], a button
 * under each to add one, as on an account's or a category's page, where both always show: Add
 * expense is the page's main action, Add income the other. Without buttons, a side with no
 * transactions and nothing to its total is left out, the other taking the whole width, and with
 * neither there are no tiles. The tiles are [tileColor]: on a page's tinted header, the page's
 * surface, which the tint stands off; on the page, the panels' surfaceVariant.
 * Where the totals count transfers, as Reports' can, [transfersCountedFor] names the accounts they
 * were counted for, and the counts take them in as the totals do (see [tileTransactions]).
 * The totals hide by [incomeKind] and [expensesKind], or with any amount where all they count says a balance.
 * A tile opens what it's given to, [incomeHeaderCardClicked] or [expenseHeaderCardClicked]; with
 * none, as on a category's page, it takes no tap.
 */
@Composable
fun IncomeExpensesCards(
    history: List<TransactionHistoryItem>,
    currency: String,
    income: Double,
    expenses: Double,

    hasAddButtons: Boolean,
    tileColor: Color,
    modifier: Modifier = Modifier,
    transfersCountedFor: Set<AccountId> = emptySet(),
    incomeKind: AmountKind = AmountKind.Mixed,
    expensesKind: AmountKind = AmountKind.Mixed,

    incomeHeaderCardClicked: (() -> Unit)? = null,
    expenseHeaderCardClicked: (() -> Unit)? = null,
    onAddTransaction: (TransactionType) -> Unit = {},
) {
    val (countedIn, countedOut) = tileTransactions(history, transfersCountedFor)
    val showIncome = showsTile(hasAddButtons, count = countedIn.size, total = income)
    val showExpenses = showsTile(hasAddButtons, count = countedOut.size, total = expenses)
    if (!showIncome && !showExpenses) return

    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    TilesRow(modifier) {
        if (showIncome) {
            Tile(
                glyph = R.drawable.ic_income,
                label = stringResource(R.string.income),
                figure = figureAndCode(income.format(currency, countedIn.tileKind(incomeKind)), currency),
                figureColor = incomeGreen(tileColor),
                detail = greyText(countText(countedIn.size), grey),
                addButtonText = if (hasAddButtons) stringResource(R.string.add_income) else null,
                tileColor = tileColor,
                onClick = incomeHeaderCardClicked,
            ) {
                onAddTransaction(TransactionType.INCOME)
            }
        }

        if (showExpenses) {
            Tile(
                glyph = R.drawable.ic_expense,
                label = stringResource(R.string.expenses),
                figure = figureAndCode(expenses.format(currency, countedOut.tileKind(expensesKind)), currency),
                // Money out, in the tile's text color.
                figureColor = readableOn(tileColor),
                detail = greyText(countText(countedOut.size), grey),
                addButtonText = if (hasAddButtons) stringResource(R.string.add_expense) else null,
                mainButton = true,
                tileColor = tileColor,
                onClick = expenseHeaderCardClicked,
            ) {
                onAddTransaction(TransactionType.EXPENSE)
            }
        }
    }
}

/**
 * Home's income and expense tiles: as [IncomeExpensesCards]', each with its total alone, shortened
 * from 100k on, hidden by [incomeKind] and [expensesKind].
 * @param figuresModifier draws the two totals, apart from their tiles and labels.
 */
@Composable
fun IncomeExpensesTotals(
    currency: String,
    income: Double,
    expenses: Double,
    onIncomeClick: () -> Unit,
    onExpensesClick: () -> Unit,
    modifier: Modifier = Modifier,
    figuresModifier: Modifier = Modifier,
    incomeKind: AmountKind = AmountKind.Mixed,
    expensesKind: AmountKind = AmountKind.Mixed,
) {
    val tileColor = MaterialTheme.colorScheme.surfaceVariant
    TilesRow(modifier) {
        Tile(
            glyph = R.drawable.ic_income,
            label = stringResource(R.string.income),
            figure = figureAndCode(formatAmount(income, currency, shorten = true, incomeKind), currency),
            figureColor = incomeGreen(tileColor),
            tileColor = tileColor,
            figuresModifier = figuresModifier,
            figureEnd = 4.dp,
            onClick = onIncomeClick,
        )
        Tile(
            glyph = R.drawable.ic_expense,
            label = stringResource(R.string.expenses),
            figure = figureAndCode(formatAmount(expenses, currency, shorten = true, expensesKind), currency),
            // Money out, in the tile's text color.
            figureColor = readableOn(tileColor),
            tileColor = tileColor,
            figuresModifier = figuresModifier,
            figureEnd = 4.dp,
            onClick = onExpensesClick,
        )
    }
}

/**
 * The transactions each tile counts, income first: the [history]'s income and its expenses,
 * and, where the totals count transfers, each transfer into one of the [transfersCountedFor]
 * accounts as income and each one out of them as an expense, as the totals add them up. A transfer
 * between two of them counts on both sides; with none named, transfers count on neither.
 */
internal fun tileTransactions(
    history: List<TransactionHistoryItem>,
    transfersCountedFor: Set<AccountId>,
): Pair<List<Transaction>, List<Transaction>> {
    val transactions = history.filterIsInstance<TransactionHistoryEntry>().map { it.transaction }
    val income = transactions.filter { it is Income || (it is Transfer && it.toAccount in transfersCountedFor) }
    val expenses = transactions.filter { it is Expense || (it is Transfer && it.fromAccount in transfersCountedFor) }
    return income to expenses
}

// The totals leave out what's left out of the statistics, though the tiles count it.
private fun List<Transaction>.tileKind(kind: AmountKind): AmountKind = countedInStats().totalKind(kind)

/**
 * Whether a side, income or expenses, has its tile: always where the page has Add buttons,
 * [hasAddButtons]; without them, only when it has transactions, [count], or something to its
 * [total].
 */
internal fun showsTile(hasAddButtons: Boolean, count: Int, total: Double): Boolean =
    hasAddButtons || count > 0 || total != 0.0

/**
 * An investment account's tiles: the money invested, with the cash beside it (or the transfers in,
 * when its cash isn't entered) and a button to transfer more; and the gain on it, or a dash before a
 * value was entered, with a button to enter one, the page's main action. There's no glyph for them,
 * and only their buttons take a tap. Where the gain hides and what tells it with it, so do its return and
 * the color that says whether it's one.
 */
@Composable
fun InvestmentCards(
    currency: String,
    invested: Double,
    gain: Double?,
    cash: Double?,
    transfersIn: Int,
    tileColor: Color,
    onAddTransfer: () -> Unit,
    onUpdateValue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = readableOn(tileColor)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    TilesRow(modifier) {
        Tile(
            label = stringResource(R.string.invested),
            figure = figureAndCode(invested.format(currency, AmountKind.Invested), currency),
            figureColor = text,
            detail = if (cash != null) {
                figureThenWords(
                    figure = amountAndCode(cash, currency, AmountKind.Balance),
                    figureColor = text,
                    words = stringResource(R.string.not_invested),
                    grey = grey,
                )
            } else {
                greyText("$transfersIn ${stringResource(R.string.transfers_in)}".unbroken(), grey)
            },
            addButtonText = stringResource(R.string.add_transfer),
            tileColor = tileColor,
            onAddClick = onAddTransfer,
        )

        // Green for a gain, red for a loss, below zero, also in minimal colors.
        val tone = when {
            gain == null || AmountPrivacy.hidesSign(AmountKind.Invested) -> text
            gain < 0 -> expenseRed(tileColor)
            else -> incomeGreen(tileColor)
        }
        Tile(
            label = stringResource(R.string.gain),
            figure = gain?.let {
                figureAndCode(plusSign(it, AmountKind.Invested) + it.format(currency, AmountKind.Invested), currency)
            }
                ?: buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(NoValue) } },
            figureColor = tone,
            detail = figureThenWords(
                figure = gain?.let { formatGainPercent(it, invested) }
                    ?.let { if (AmountPrivacy.hidesHint(AmountKind.Invested)) HiddenAmount else it } ?: NoValue,
                figureColor = tone,
                words = stringResource(R.string.investment_return),
                grey = grey,
            ),
            addButtonText = stringResource(R.string.update_value),
            mainButton = true,
            tileColor = tileColor,
            onAddClick = onUpdateValue,
        )
    }
}

private const val NoValue = "–"

/** A tile of [TotalsTiles]: its [label], its [total] in [currency], hidden by its [kind], and its [count]. */
@Immutable
data class TotalTile(
    val label: String,
    val total: Double,
    val currency: String,
    val count: String,
    val kind: AmountKind = AmountKind.Mixed,
)

/**
 * Tiles of totals, as Home's but with no glyph and no button, as the loans list has them: each
 * one's label in grey, its total with its code in the text color, and what it counts in grey. They
 * open nothing. With no [tiles] there are none.
 */
@Composable
fun TotalsTiles(
    tiles: List<TotalTile>,
    tileColor: Color,
    modifier: Modifier = Modifier,
) {
    if (tiles.isEmpty()) return
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    TilesRow(modifier) {
        tiles.forEach { tile ->
            Tile(
                label = tile.label,
                figure = figureAndCode(tile.total.format(tile.currency, tile.kind), tile.currency),
                figureColor = readableOn(tileColor),
                detail = greyText(tile.count.unbroken(), grey),
                tileColor = tileColor,
            )
        }
    }
}

// Two tiles side by side, 16 dp from the screen's sides and 12 dp apart, as tall as each other:
// their buttons line up. One alone takes the whole width, and so do two where either one's figure
// is wider than half of it: they go one above the other, as a figure is never cut or made smaller.
@Composable
private fun TilesRow(modifier: Modifier = Modifier, tiles: @Composable () -> Unit) {
    Layout(
        content = tiles,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) { measurables, constraints ->
        val gap = TilesGap.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        // A tile is no narrower than its widest word, with the space after it: the figure's number,
        // which doesn't break.
        val sideBySide = measurables.size == 2 &&
            measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }
        if (sideBySide) {
            val height = measurables.maxOf { it.minIntrinsicHeight(half) }
            val (start, end) = measurables.map { it.measure(Constraints.fixed(half, height)) }
            layout(width, height) {
                start.placeRelative(0, 0)
                end.placeRelative(width - half, 0)
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }
            layout(width, placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)) {
                var y = 0
                placeables.forEach {
                    it.placeRelative(0, y)
                    y += it.height + gap
                }
            }
        }
    }
}

private val TilesGap = 12.dp

// "2 transactions": the count and the word on one line.
@Composable
@ReadOnlyComposable
private fun countText(count: Int): String =
    "$count ${pluralStringResource(R.plurals.transactions, count)}".unbroken()

private fun greyText(text: String, grey: Color): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(color = grey)) { append(text) }
}

// A tile's third line: its figure in [figureColor], then what it is in grey, kept whole on the
// next line where the two don't fit.
private fun figureThenWords(figure: String, figureColor: Color, words: String, grey: Color) = buildAnnotatedString {
    withStyle(SpanStyle(color = figureColor)) { append(figure) }
    append(" ")
    withStyle(SpanStyle(color = grey)) { append(words.unbroken()) }
}

/**
 * A tile: its [glyph], when there's one, and its [label] in grey; its [figure] in [figureColor]; its
 * [detail], a count or a second figure, when it has one; and, with [addButtonText], the button that
 * adds to it, 8 dp in from the tile's sides and bottom: in the accent where it's the page's main
 * action, [mainButton], outlined otherwise. The text's colors are worked out on [tileColor].
 * @param figuresModifier draws the figure and the detail, apart from the tile: named for them.
 * @param figureEnd how near the tile's end the figure comes before its code goes on the next line.
 * @param onClick what a tap on the tile does; with none, the tile isn't tappable.
 */
@Suppress("ModifierNaming", "ModifierParameter")
@Composable
private fun Tile(
    label: String,
    figure: AnnotatedString,
    figureColor: Color,
    tileColor: Color,
    figuresModifier: Modifier = Modifier,
    figureEnd: Dp = 16.dp,
    detail: AnnotatedString? = null,
    addButtonText: String? = null,
    mainButton: Boolean = false,
    @DrawableRes glyph: Int? = null,
    onClick: (() -> Unit)? = null,
    onAddClick: () -> Unit = {},
) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    // As big as the row of tiles makes it.
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .glass(tileColor, rim = MaterialTheme.shapes.extraLarge)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(top = 16.dp, bottom = if (addButtonText != null) 8.dp else 16.dp),
    ) {
        Row(
            // A glyph has room of its own around it, so its drawing starts where the figure does.
            modifier = Modifier.padding(start = if (glyph != null) 8.dp else 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                NivyIcon(icon = glyph, tint = grey)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(color = grey, fontWeight = FontWeight.Normal),
            )
        }

        Column(figuresModifier.padding(start = 16.dp)) {
            Spacer(Modifier.height(4.dp))
            Text(
                modifier = Modifier.padding(end = figureEnd),
                text = figure,
                style = MaterialTheme.typography.numberTitleLarge.copy(
                    color = figureColor,
                    fontWeight = FontWeight.Normal,
                ),
            )
            if (detail != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    modifier = Modifier.padding(end = 16.dp),
                    text = detail,
                    style = MaterialTheme.typography.labelMedium.copy(color = grey, fontWeight = FontWeight.Normal),
                )
            }
        }

        if (addButtonText != null) {
            Spacer(Modifier.height(16.dp))
            // Where the other tile is taller, the button stays at the bottom, in line with its.
            Spacer(Modifier.weight(1f))
            // 8 dp inside the tile on three sides: corners concentric with the tile's.
            val shape = nestedShape(8.dp)
            val fill = if (mainButton) Nivy else tileColor
            NivyButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .then(if (mainButton) Modifier else Modifier.outline(SoftOutline, shape)),
                text = addButtonText,
                backgroundColor = fill,
                shape = shape,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = readableOn(fill),
                    fontWeight = FontWeight.Bold,
                ),
                wrapContentMode = false,
                onClick = onAddClick,
            )
        }
    }
}
