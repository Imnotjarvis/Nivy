package com.nivy.widget.look

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.NoRippleOverride
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.unit.ColorProvider
import com.nivy.base.model.TransactionType
import com.nivy.ui.R as UiR

/**
 * What a widget's buttons add, in the order they're in on every widget, the one used most first. Each has
 * its [glyph], the [word] for it alone ("Expense") and the [label] that says what a tap does ("Add
 * expense"), which TalkBack reads.
 */
enum class WidgetAdd(
    val type: TransactionType,
    @get:DrawableRes val glyph: Int,
    @get:StringRes val word: Int,
    @get:StringRes val label: Int,
) {
    EXPENSE(TransactionType.EXPENSE, UiR.drawable.ic_expense, UiR.string.expense, UiR.string.add_expense),
    INCOME(TransactionType.INCOME, UiR.drawable.ic_income, UiR.string.income, UiR.string.add_income),
    TRANSFER(TransactionType.TRANSFER, UiR.drawable.ic_transfer, UiR.string.transfer, UiR.string.add_transfer),
}

/** What a button shows, in its middle: [sizeOf] says how much room it takes. */
@Immutable
sealed interface AddForm {
    /** Its glyph alone. */
    data object Glyph : AddForm

    /** Its glyph alone, [size] large, in a button too small for one as large as the others'. */
    data class SmallGlyph(val size: Dp) : AddForm

    /** Its glyph and, beside it, [word]. */
    data class Beside(val word: String, val size: WidgetTextSize) : AddForm

    /** Its glyph and, under it, [word]. */
    data class Over(val word: String, val size: WidgetTextSize) : AddForm
}

/** How a button is drawn: a widget's main one in the accent, the others more quietly, so that it leads. */
enum class AddFill {
    /** The main button. */
    Accent,

    /** One of the others where all of a widget's page is buttons. */
    Panel,

    /** One of the others beside tiles, which it would look like if it were filled too. */
    Outlined,
}

/**
 * A button that adds [add]: the block that [modifier] sizes, its glyph and its word as [form] has them.
 * It only draws the button. A tap adds something by [adds], on the button's own [modifier], or on a box
 * around it where more than the button takes the tap: it then [showsPress] itself.
 */
@Composable
fun AddButton(
    add: WidgetAdd,
    form: AddForm,
    fill: AddFill,
    colors: WidgetColors,
    corners: WidgetCorners,
    modifier: GlanceModifier = GlanceModifier,
    showsPress: Boolean = false,
) {
    when (fill) {
        AddFill.Accent -> Box(modifier.block(corners, colors.accent), Alignment.Center) {
            Content(add, form, glyphColor = colors.onAccent, wordColor = colors.onAccent)
            if (showsPress) Press()
        }

        AddFill.Panel -> Box(modifier.block(corners, colors.panel), Alignment.Center) {
            Content(add, form, glyphColor = colors.glyphOf(add), wordColor = colors.text)
            if (showsPress) Press()
        }

        // Glance has no borders: the outline is what a smaller block in the page's color leaves of it.
        AddFill.Outlined -> Box(modifier.block(corners, colors.panel).padding(OutlineWidth)) {
            Box(GlanceModifier.fillMaxSize().insideOutline(corners, colors.surface), Alignment.Center) {
                Content(add, form, glyphColor = colors.glyphOf(add), wordColor = colors.text)
                if (showsPress) Press()
            }
        }
    }
}

/**
 * Makes a tap on this do [onClick], which adds [add], and names it for TalkBack by that. The words drawn
 * in it aren't read as well. A press shows over all of this, unless the button in it shows it
 * ([showsPress] false here, true there).
 */
fun GlanceModifier.adds(
    add: WidgetAdd,
    context: Context,
    onClick: Action,
    showsPress: Boolean = true,
): GlanceModifier {
    val label = context.getString(add.label)
    return clickable(onClick, if (showsPress) NoRippleOverride else R.drawable.widget_no_press)
        .semantics { contentDescription = label }
}

/** How much room a button's glyph and word take in [form], for a layout to find the one that fits. */
fun WidgetRuler.sizeOf(form: AddForm): DpSize = when (form) {
    AddForm.Glyph -> DpSize(GlyphAlone, GlyphAlone)
    is AddForm.SmallGlyph -> DpSize(form.size, form.size)
    is AddForm.Beside -> DpSize(
        width = GlyphBesideText + BesideGap + wordWidth(form.word, form.size),
        height = max(GlyphBesideText, lineHeight(form.size)),
    )
    is AddForm.Over -> DpSize(
        width = max(GlyphAlone, wordWidth(form.word, form.size)),
        height = GlyphAlone + form.gap + lineHeight(form.size),
    )
}

private fun WidgetRuler.wordWidth(word: String, size: WidgetTextSize): Dp = width(word, size, WordWeight)

@Composable
private fun Content(add: WidgetAdd, form: AddForm, glyphColor: ColorProvider, wordColor: ColorProvider) {
    when (form) {
        AddForm.Glyph -> WidgetGlyph(add.glyph, GlyphAlone, glyphColor)
        is AddForm.SmallGlyph -> WidgetGlyph(add.glyph, form.size, glyphColor)
        is AddForm.Beside -> Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetGlyph(add.glyph, GlyphBesideText, glyphColor)
            Spacer(GlanceModifier.width(BesideGap))
            Word(form.word, form.size, wordColor)
        }

        is AddForm.Over -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WidgetGlyph(add.glyph, GlyphAlone, glyphColor)
            Spacer(GlanceModifier.height(form.gap))
            Word(form.word, form.size, wordColor)
        }
    }
}

// A press on what takes the tap reaches all that's in it, and shows where this is.
@Composable
private fun Press() {
    Image(ImageProvider(R.drawable.widget_press), contentDescription = null, GlanceModifier.fillMaxSize())
}

// The button's name says it already.
@Composable
private fun Word(word: String, size: WidgetTextSize, color: ColorProvider) {
    WidgetText(word, size, color, weight = WordWeight, description = null)
}

/**
 * One of the app's glyphs, [size] large, in [color]: 24 dp alone and 20 dp beside a text, as the app's
 * icons are, or smaller where there's no room for that. [description] says what it means to TalkBack
 * where no word beside it does.
 */
@Composable
fun WidgetGlyph(
    @DrawableRes glyph: Int,
    size: Dp,
    color: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
    description: String? = null,
) {
    Image(
        provider = ImageProvider(glyph),
        contentDescription = description,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

// In the color of what it adds: green for money in, the text's color for the others, as in the app.
private fun WidgetColors.glyphOf(add: WidgetAdd): ColorProvider = if (add == WidgetAdd.INCOME) incomeButton else text

private val WordWeight = WidgetWeight.Semibold
private val GlyphAlone = 24.dp
private val GlyphBesideText = 20.dp
private val BesideGap = 8.dp

// Closer to a small word, as in a small button.
private val AddForm.Over.gap: Dp get() = if (size == WidgetTextSize.Sp12) 4.dp else 8.dp
