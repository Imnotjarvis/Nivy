package com.nivy.insights.scene.draw

import com.nivy.base.time.TimeConverter
import com.nivy.base.time.endOf
import com.nivy.base.time.startOf
import com.nivy.data.insights.SavedLink
import com.nivy.data.model.CategoryId
import com.nivy.navigation.FigureScreen
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import java.util.UUID

/**
 * The page a panel's link opens: the expenses of its days, both whole, in the phone's time zone by
 * [timeConverter]; its category's, those of none, or every one's. Its title is the link's, or [expenses], the
 * app's word for them, where that has none.
 */
internal fun SavedLink.asFigure(expenses: String, timeConverter: TimeConverter): FigureScreen = FigureScreen(
    figure = Figure(
        kind = FigureKind.Expenses,
        range = ClosedTimeRange(from = timeConverter.startOf(from), to = timeConverter.endOf(to)),
        categories = if (everyCategory) {
            FigureCategories.All
        } else {
            FigureCategories.Only(category?.let { CategoryId(UUID.fromString(it)) })
        },
    ),
    title = title.ifEmpty { expenses },
    period = period,
)
