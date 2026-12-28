package com.nivy.widget.balance

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import com.nivy.ui.R
import com.nivy.widget.look.AddButton
import com.nivy.widget.look.AddFill
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetColors
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetGlyph
import com.nivy.widget.look.WidgetLook
import com.nivy.widget.look.WidgetRun
import com.nivy.widget.look.WidgetText
import com.nivy.widget.look.adds
import com.nivy.widget.look.block
import com.nivy.widget.look.paddingBySide
import com.nivy.widget.look.rememberWidgetRuler
import com.nivy.widget.look.surface

/** What a tap does: on a button, adds what the button names; anywhere else, opens the app. */
internal class WidgetActions(
    val onAdd: (WidgetAdd) -> Action,
    val onWidgetClick: Action,
)

/**
 * The balance widget, Home in small: in the app's font, theme and colors, the balance, this month's income
 * and expenses on two tiles, and the buttons that add a transaction. How much of it shows, and how,
 * follows the room the launcher gives it: [layOut] works it out, and this only draws what it says.
 */
@Composable
internal fun WalletBalanceWidgetContent(words: WidgetWords, look: WidgetLook, actions: WidgetActions) {
    val size = LocalSize.current
    val corners = look.corners(size)
    val ruler = rememberWidgetRuler()
    val layout = remember(size, corners, words, ruler) { layOut(size, corners, words, ruler) }
    WidgetPen(look.colors(), corners, actions).Widget(layout)
}

/** Draws each of the widget's looks in its [colors], with its [corners], to be tapped for its [actions]. */
private class WidgetPen(
    private val colors: WidgetColors,
    private val corners: WidgetCorners,
    private val actions: WidgetActions,
) {
    @Composable
    fun Widget(layout: WidgetLayout, modifier: GlanceModifier = GlanceModifier) {
        Box(modifier.fillMaxSize().surface(corners, colors.surface).clickable(actions.onWidgetClick)) {
            when (layout) {
                is WidgetLayout.Locked -> Locked(layout)
                is WidgetLayout.Small -> Small(layout)
                is WidgetLayout.Short -> Short(layout)
                is WidgetLayout.Column -> Narrow(layout)
                is WidgetLayout.Page -> Page(layout)
            }
        }
    }

    @Composable
    private fun Locked(layout: WidgetLayout.Locked) {
        Box(GlanceModifier.fillMaxSize(), Alignment.Center) {
            Lines(layout.text, alignment = Alignment.CenterHorizontally, scale = layout.textScale)
        }
    }

    @Composable
    private fun Small(layout: WidgetLayout.Small) {
        Box(GlanceModifier.fillMaxSize().paddingBySide(start = layout.start), Alignment.CenterStart) {
            Column {
                Lines(layout.label, scale = layout.textScale)
                Spacer(GlanceModifier.height(layout.gap))
                Lines(layout.balance, scale = layout.textScale)
            }
        }
    }

    @Composable
    private fun Short(layout: WidgetLayout.Short) {
        Row(
            GlanceModifier.fillMaxSize().paddingBySide(start = layout.start, end = layout.end),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(GlanceModifier.defaultWeight()) {
                Lines(layout.label)
                Lines(layout.balance)
                layout.spent?.let { spent ->
                    Spacer(GlanceModifier.height(LineGap))
                    Lines(spent)
                }
            }
            layout.buttons.forEach { button ->
                Spacer(GlanceModifier.width(Gap))
                Add(button.add, button.form, GlanceModifier.size(ShortButtonWidth, layout.buttonHeight))
            }
        }
    }

    @Composable
    private fun Narrow(layout: WidgetLayout.Column) {
        Column(GlanceModifier.fillMaxSize()) {
            Column(GlanceModifier.fillMaxWidth().paddingBySide(start = layout.start, top = layout.top)) {
                Lines(layout.label)
                Lines(layout.balance)
                layout.spent?.let { spent ->
                    Spacer(GlanceModifier.height(LineGap))
                    Lines(spent)
                }
            }
            val room = GlanceModifier.fillMaxWidth().defaultWeight()
            layout.tile?.let { tile ->
                Box(room.padding(horizontal = corners.inset, vertical = Gap)) {
                    Tile(GlanceModifier.fillMaxSize()) { MonthTile(tile) }
                }
            } ?: Spacer(room)
            Row(GlanceModifier.fillMaxWidth().foot()) {
                Add(WidgetAdd.EXPENSE, layout.button, GlanceModifier.defaultWeight().height(ButtonHeight))
            }
        }
    }

    @Composable
    private fun MonthTile(tile: WidgetLayout.MonthTile) {
        when (tile) {
            is WidgetLayout.MonthTile.Figures -> {
                tile.month?.let { month ->
                    Lines(month)
                    Spacer(GlanceModifier.height(LineGap))
                }
                Figure(R.drawable.ic_income, named(R.string.income), tile.income, tile.glyph)
                Figure(R.drawable.ic_expense, named(R.string.expenses), tile.expenses, tile.glyph)
            }

            is WidgetLayout.MonthTile.Spent -> {
                Lines(tile.label)
                Lines(tile.amount)
            }
        }
    }

    // A glyph says what its amount is, to TalkBack too.
    @Composable
    private fun Figure(@DrawableRes glyph: Int, name: String, amount: WidgetLines, glyphSize: Dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetGlyph(glyph, glyphSize, colors.gray, description = name)
            Spacer(GlanceModifier.width(Gap))
            Lines(amount)
        }
    }

    @Composable
    private fun Page(layout: WidgetLayout.Page) {
        Column(GlanceModifier.fillMaxSize()) {
            PageTop(layout)
            layout.monthOverTiles?.let { month ->
                Lines(month, GlanceModifier.paddingBySide(start = layout.start, bottom = LineGap))
            }
            val room = GlanceModifier.fillMaxWidth().defaultWeight()
            if (layout.tiles != null) {
                val height = layout.tiles.height
                Tiles(layout.tiles, if (height != null) GlanceModifier.fillMaxWidth().height(height) else room)
            }
            when {
                layout.lines.isNotEmpty() -> MonthLines(layout, room)
                layout.tiles != null -> Spacer(GlanceModifier.height(Gap))
                else -> Spacer(room)
            }
            Buttons(layout.buttons)
        }
    }

    @Composable
    private fun PageTop(layout: WidgetLayout.Page) {
        Column(
            GlanceModifier.fillMaxWidth()
                .paddingBySide(start = layout.start, top = layout.top, bottom = layout.underBalance),
        ) {
            // The month at the end of the label's line is the tiles'. TalkBack would read it between the label and
            // the balance, as if the balance were the month's: the label's line says both before it.
            val saysBoth = layout.monthAtEnd != null
            Row(GlanceModifier.fillMaxWidth()) {
                val label = layout.label.whole
                Lines(layout.label, description = if (saysBoth) "$label ${layout.balance.whole}" else label)
                layout.monthAtEnd?.let { month ->
                    Spacer(GlanceModifier.defaultWeight())
                    Lines(month, GlanceModifier.paddingBySide(end = layout.start))
                }
            }
            Lines(layout.balance, description = layout.balance.whole.takeIf { !saysBoth })
            layout.spent?.let { spent ->
                Spacer(GlanceModifier.height(LineGap))
                Lines(spent)
            }
        }
    }

    @Composable
    private fun Tiles(tiles: WidgetLayout.Tiles, modifier: GlanceModifier = GlanceModifier) {
        Row(modifier.padding(horizontal = corners.inset)) {
            val each = GlanceModifier.defaultWeight().fillMaxHeight()
            Tile(each) { Total(R.drawable.ic_income, tiles.incomeLabel, tiles.income, tiles.glyphs) }
            Spacer(GlanceModifier.width(Gap))
            Tile(each) { Total(R.drawable.ic_expense, tiles.expensesLabel, tiles.expenses, tiles.glyphs) }
        }
    }

    @Composable
    private fun Total(@DrawableRes glyph: Int, label: WidgetLines, total: WidgetLines, hasGlyph: Boolean) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasGlyph) {
                WidgetGlyph(glyph, GlyphBesideText, colors.gray)
                Spacer(GlanceModifier.width(Gap))
            }
            Lines(label)
        }
        Spacer(GlanceModifier.height(LineGap))
        Lines(total)
    }

    // In the middle of the room between the tiles and the buttons.
    @Composable
    private fun MonthLines(layout: WidgetLayout.Page, modifier: GlanceModifier = GlanceModifier) {
        Box(modifier.paddingBySide(start = layout.start), Alignment.CenterStart) {
            Column {
                layout.lines.forEachIndexed { index, line ->
                    if (index > 0) Spacer(GlanceModifier.height(LineGap))
                    Lines(line)
                }
            }
        }
    }

    @Composable
    private fun Buttons(buttons: WidgetLayout.PageButtons) {
        Row(GlanceModifier.fillMaxWidth().foot()) {
            Add(WidgetAdd.EXPENSE, buttons.expense, GlanceModifier.defaultWeight().height(ButtonHeight))
            listOf(WidgetAdd.INCOME, WidgetAdd.TRANSFER).forEach { add ->
                Spacer(GlanceModifier.width(Gap))
                Add(add, AddForm.Glyph, GlanceModifier.size(buttons.others, ButtonHeight))
            }
        }
    }

    private fun GlanceModifier.foot(): GlanceModifier =
        paddingBySide(start = corners.inset, end = corners.inset, bottom = corners.inset)

    // The expense's is the main one. The others are outlined, as filled they'd look like the tiles.
    @Composable
    private fun Add(add: WidgetAdd, form: AddForm, modifier: GlanceModifier = GlanceModifier) {
        AddButton(
            add = add,
            form = form,
            fill = if (add == WidgetAdd.EXPENSE) AddFill.Accent else AddFill.Outlined,
            colors = colors,
            corners = corners,
            modifier = modifier.adds(add, LocalContext.current, actions.onAdd(add)),
        )
    }

    @Composable
    private fun Tile(modifier: GlanceModifier = GlanceModifier, content: @Composable ColumnScope.() -> Unit) {
        Box(modifier.block(corners, colors.panel), Alignment.CenterStart) {
            Column(GlanceModifier.paddingBySide(start = corners.textInBlock), content = content)
        }
    }

    @Composable
    private fun Lines(
        text: WidgetLines,
        modifier: GlanceModifier = GlanceModifier,
        alignment: Alignment.Horizontal = Alignment.Start,
        scale: Float = 1f,
        description: String? = text.whole,
    ) {
        Column(modifier, horizontalAlignment = alignment) {
            text.lines.forEachIndexed { index, line ->
                WidgetText(
                    runs = line.map { WidgetRun(it.text, colorOf(it.tone), it.weight) },
                    size = text.size,
                    // The first line says it all to TalkBack.
                    description = description.takeIf { index == 0 },
                    scale = scale,
                )
            }
        }
    }

    private fun colorOf(tone: Tone): ColorProvider = when (tone) {
        Tone.Text -> colors.text
        Tone.Gray -> colors.gray
        Tone.Income -> colors.income
        Tone.Loss -> colors.loss
    }

    @Composable
    @ReadOnlyComposable
    private fun named(id: Int): String = LocalContext.current.resources.getString(id)
}
