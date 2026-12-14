package com.nivy.widget.balance

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nivy.ui.R
import com.nivy.widget.balance.R as WidgetR

/**
 * The balance widget in the app's theme and colors, as the settings choose them: the balance, then
 * this month's name and its income and expenses, in one centered column; under them three round
 * buttons, spread evenly, that add an income, an expense or a transfer. How much of it shows, and
 * how, follows the room the launcher gives it ([WidgetFit]). Glance draws in the platform's font,
 * not the app's.
 */
@Composable
internal fun WalletBalanceWidgetContent(
    appLocked: Boolean,
    balance: String,
    currency: String,
    period: String,
    income: String,
    expense: String,
    colors: WidgetColors,
    cornerRadius: Dp,
    actions: WidgetActions,
) {
    val resources = LocalContext.current.resources
    val fit = WidgetFit.of(LocalSize.current)
    Box(
        GlanceModifier
            // The app's surface. From Android 12 its corners are the app's radius; before, the
            // drawable's own 16 dp.
            .background(
                ImageProvider(WidgetR.drawable.balance_widget_surface),
                ContentScale.FillBounds,
                ColorFilter.tint(colors.provider(WidgetTones::surface)),
            )
            .cornerRadius(cornerRadius)
            .clickable(actions.onWidgetClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (appLocked) {
                Text(
                    modifier = GlanceModifier.padding(8.dp),
                    text = resources.getString(R.string.app_locked),
                    style = TextStyle(
                        fontSize = 25.sp,
                        color = colors.provider(WidgetTones::text),
                        textAlign = TextAlign.Center
                    )
                )
            } else {
                Balance(balance, currency, colors, fit)
                Figures(period, income, expense, colors, fit)
                if (fit.buttons) Buttons(colors, actions)
            }
        }
    }
}

/** What a tap does: on a button, adds what the button names; anywhere else, opens the app. */
internal class WidgetActions(
    val onIncomeClick: Action,
    val onExpenseClick: Action,
    val onTransferClick: Action,
    val onWidgetClick: Action,
)

/**
 * The looks the widget has for the room the launcher gives it. Glance draws one for each [size],
 * and the launcher shows the largest that fits; where none does, the smallest. Each fits from its
 * size up, figures and balance in full: nothing wraps, and nothing is cut off.
 */
internal enum class WidgetFit(
    val size: DpSize,
    val balanceSize: TextUnit,
    val codeSize: TextUnit,
    val balanceTop: Dp,
    val figuresOnTwoLines: Boolean,
    val buttons: Boolean,
) {
    // Less than 200 dp tall: the balance, and the month with its figures, in about 108 dp. The
    // buttons give way; a tap on the widget still opens the app.
    Short(DpSize(240.dp, 120.dp), 28.sp, 25.sp, 0.dp, figuresOnTwoLines = true, buttons = false),

    // Less than 320 dp wide: the figures on two lines, as side by side they can take 297 dp. The
    // balance is smaller, to fit a large one in 240 dp and to leave the second line its height.
    Narrow(DpSize(240.dp, 200.dp), 28.sp, 25.sp, 12.dp, figuresOnTwoLines = true, buttons = true),

    // The figures side by side: 320 dp leaves room for a phone's font a little wider than Roboto.
    Wide(DpSize(320.dp, 200.dp), 34.sp, 30.sp, 12.dp, figuresOnTwoLines = false, buttons = true);

    companion object {
        val sizes = entries.map { it.size }.toSet()

        /** The look for [size]: the largest that fits it, as a launcher picks; the smallest if none does. */
        fun of(size: DpSize): WidgetFit =
            entries.lastOrNull { size.width >= it.size.width && size.height >= it.size.height } ?: Short
    }
}

@Composable
private fun Balance(
    balance: String,
    currency: String,
    colors: WidgetColors,
    fit: WidgetFit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier.padding(start = 12.dp, end = 12.dp, top = fit.balanceTop),
    ) {
        Text(
            text = balance,
            style = TextStyle(
                fontSize = fit.balanceSize,
                fontWeight = FontWeight.Bold,
                color = colors.provider(WidgetTones::text)
            )
        )
        Spacer(GlanceModifier.width(8.dp))
        // The code after the number, as everywhere in the app.
        Text(
            text = currency,
            style = TextStyle(
                fontSize = fit.codeSize,
                color = colors.provider(WidgetTones::text)
            )
        )
    }
}

@Composable
private fun Figures(
    period: String,
    income: String,
    expense: String,
    colors: WidgetColors,
    fit: WidgetFit,
) {
    val resources = LocalContext.current.resources
    // Grey, as the app's context is: the month the figures under it are for (the balance is all time's).
    if (period.isNotEmpty()) {
        Text(
            text = period,
            modifier = GlanceModifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            style = TextStyle(
                fontSize = 14.sp,
                color = colors.provider(WidgetTones::gray),
                textAlign = TextAlign.Center
            )
        )
    }
    val incomeFigure = FigureContent(
        glyph = R.drawable.ic_income,
        glyphColor = colors.provider(WidgetTones::income),
        name = resources.getString(R.string.income),
        amount = income,
    )
    val expenseFigure = FigureContent(
        glyph = R.drawable.ic_expense,
        glyphColor = colors.provider(WidgetTones::expense),
        name = resources.getString(R.string.expenses),
        amount = expense,
    )
    // The glyphs' boxes hold their ink 8 dp in from the start: as much room at a line's end centers
    // the ink.
    if (fit.figuresOnTwoLines) {
        // Each on a line of its own, centered, the lines only as tall as their text.
        Figure(incomeFigure, colors, GlanceModifier.padding(end = 8.dp), glyphHeight = LineGlyphHeight)
        Figure(expenseFigure, colors, GlanceModifier.padding(end = 8.dp), glyphHeight = LineGlyphHeight)
    } else {
        Row(
            GlanceModifier.padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Figure(incomeFigure, colors)
            Spacer(GlanceModifier.width(12.dp))
            Figure(expenseFigure, colors)
        }
    }
}

private class FigureContent(
    @DrawableRes val glyph: Int,
    val glyphColor: ColorProvider,
    val name: String,
    val amount: String,
)

// A figure, not a button: plain text beside its colored glyph, no fill. The glyph's box is 32 dp
// square, its ink 16 dp in the middle: a lower box crops only the empty rows above and below.
@Composable
private fun Figure(
    figure: FigureContent,
    colors: WidgetColors,
    modifier: GlanceModifier = GlanceModifier,
    glyphHeight: Dp = GlyphSize,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(figure.glyph),
            contentDescription = figure.name,
            modifier = GlanceModifier.size(GlyphSize, glyphHeight),
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.tint(figure.glyphColor),
        )
        Text(
            text = figure.amount,
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.provider(WidgetTones::text)
            )
        )
    }
}

@Composable
private fun Buttons(
    colors: WidgetColors,
    actions: WidgetActions,
) {
    val resources = LocalContext.current.resources
    Row(
        GlanceModifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionButton(
            glyph = R.drawable.ic_income,
            glyphColor = colors.provider(WidgetTones::income),
            label = resources.getString(R.string.add_income),
            colors = colors,
            onClick = actions.onIncomeClick,
        )
        ActionButton(
            glyph = R.drawable.ic_expense,
            glyphColor = colors.provider(WidgetTones::expense),
            label = resources.getString(R.string.add_expense),
            colors = colors,
            onClick = actions.onExpenseClick,
        )
        ActionButton(
            glyph = R.drawable.ic_transfer,
            glyphColor = colors.provider(WidgetTones::accent),
            label = resources.getString(R.string.add_transfer),
            colors = colors,
            onClick = actions.onTransferClick,
        )
    }
}

/**
 * A neutral round button, in the grey of the app's cards, with a glyph in the color of what it
 * adds, named for TalkBack by what it adds. Its 1 dp grey ring is its edge: the fill alone hardly
 * stands apart from the widget.
 */
@Composable
private fun RowScope.ActionButton(
    @DrawableRes glyph: Int,
    glyphColor: ColorProvider,
    label: String,
    colors: WidgetColors,
    onClick: Action,
) {
    Box(
        GlanceModifier
            .defaultWeight()
            .clickable(onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            GlanceModifier
                .size(ButtonSize)
                .background(
                    ImageProvider(WidgetR.drawable.balance_widget_action),
                    ContentScale.FillBounds,
                    ColorFilter.tint(colors.provider(WidgetTones::gray)),
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                GlanceModifier
                    .size(ButtonSize - RingWidth * 2)
                    .background(
                        ImageProvider(WidgetR.drawable.balance_widget_action),
                        ContentScale.FillBounds,
                        ColorFilter.tint(colors.provider(WidgetTones::button)),
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(glyph),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(glyphColor),
                )
            }
        }
    }
}

private val ButtonSize = 52.dp
private val RingWidth = 1.dp
private val GlyphSize = 32.dp

// A figure's line on its own: its 16 sp text's height, about 21 dp, and the glyph's ink whole.
private val LineGlyphHeight = 22.dp
