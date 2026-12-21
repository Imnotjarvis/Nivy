package com.nivy.data.insights

/**
 * A slot of data the model gives for a panel of Insights' answer: references to the payload that was
 * sent, or a month or an amount of the question's. A slot its kind doesn't use is left empty.
 */
enum class PanelSlot {
    /** Series, by their ids as the payload names them: "spending", "c.3", "budget.1". */
    Series,

    /** Figures, each a label, one value and a note. */
    Items,

    /** What's picked out: a bucket, by its key, or one of the items, by its value. */
    Highlight,

    /** What a value is set against, one value: the whole of shares, a goal, or the floor savings keep. */
    Against,

    /** A month, YYYY-MM. */
    Month,

    /** A share as a fraction, 0.4 for 40%, one the question holds. */
    Rate,

    /** What a What if kind tries, one amount: a change in a month's spending, or a purchase's price. */
    Change,
}

/** Who fills a panel: its words, and what it draws. */
enum class PanelFiller {
    /** The model, by references to the payload that was sent, in words the phone checks and writes. */
    Model,

    /**
     * Nivy, all of it, from what's on the phone: a screen's own panel, which it lends Insights
     * (`ScreenPanels`, in shared:ui:components). None of what it shows is sent; the model only asks
     * for it by its kind, and gives the slots it uses.
     */
    Nivy,
}

/**
 * A kind of panel Insights' answer can hold: one of the charts or rows Nivy draws, chosen by the
 * model and drawn by the app. Each has its [key], as the answer and the schema write it, who fills it
 * ([filledBy]), and the [slots] of data the model gives for it; an answer's panels all have the same
 * fields, whatever their kind, so only the kinds offered change the schema. The model's kinds come
 * first, then Nivy's. The app only offers a kind when it has the data for it.
 */
enum class PanelKind(val key: String, val filledBy: PanelFiller, vararg uses: PanelSlot) {
    /** A finding and up to two grey lines, by the shared `PanelNote` and `ContextNote`. */
    Finding("finding", PanelFiller.Model),

    /** Up to 4 figures, each with a label, a note and a sparkline, by the shared `StatTiles`. */
    Tiles("tiles", PanelFiller.Model, PanelSlot.Items),

    /** One measure across buckets or items, one bar picked out, by the shared `LabeledBars`. */
    Bars("bars", PanelFiller.Model, PanelSlot.Series, PanelSlot.Items, PanelSlot.Highlight),

    /** Parts of a whole, each to a tenth of a percent, by the shared `ShareRows`. */
    Shares("shares", PanelFiller.Model, PanelSlot.Items, PanelSlot.Highlight, PanelSlot.Against),

    /**
     * Named values, each with a note, by Insights' `AnswerRow`: the name whole, the value beside it
     * or under it, the note under them, nothing cut at any text size.
     */
    Rows("rows", PanelFiller.Model, PanelSlot.Items),

    /**
     * The salary split now, and at a share set aside as asked, by the shared `SplitBar` and Insights'
     * `AnswerRow`, a row for each bucket with its dot.
     */
    Split("split", PanelFiller.Model, PanelSlot.Rate),

    /** What each budget spent against its limit, red past it, by the shared `BudgetRow`. */
    Budgets("budgets", PanelFiller.Model, PanelSlot.Series, PanelSlot.Highlight),

    /** How far a value is to a goal, by the shared `ProgressBar`. */
    Progress("progress", PanelFiller.Model, PanelSlot.Items, PanelSlot.Against),

    /** Income beside spending, bucket by bucket, by Trends' `PairedBars`. */
    PairedBars("pairedBars", PanelFiller.Model, PanelSlot.Highlight),

    /** What each bucket saved, the average dashed, by Trends' `SavedBars`. */
    SavedBars("savedBars", PanelFiller.Model, PanelSlot.Highlight),

    /** The share of income saved, bucket by bucket, the average dashed, by Trends' `RateLine`. */
    RateLine("rateLine", PanelFiller.Model, PanelSlot.Highlight),

    /** Each bucket's spending in parts, fixed and chosen or categories, by Trends' `StackedBars`. */
    StackedBars("stackedBars", PanelFiller.Model, PanelSlot.Series, PanelSlot.Highlight),

    /** A budget month by month against its amount, red past it, by Budgets' `TrackBars`. */
    BudgetTrack("budgetTrack", PanelFiller.Model, PanelSlot.Series),

    /** Income and spending added up through the period, by Transactions' `AddedUpLines`. */
    AddedUp("addedUp", PanelFiller.Model),

    /** The net worth month by month, with its likely course ahead: Trends'. */
    Line("line", PanelFiller.Nivy),

    /** What each account held at each month's end, and what was owed: Trends'. */
    StackedArea("stackedArea", PanelFiller.Nivy),

    /** The categories that stepped to a new level, or drift steadily: Trends'. */
    Shift("shift", PanelFiller.Nivy),

    /** Spending by weekday and part of the day: Trends'. */
    PunchCard("punchCard", PanelFiller.Nivy),

    /** The last weeks' days, shaded by what was spent: Trends'. */
    Calendar("calendar", PanelFiller.Nivy),

    /** Where the months ahead may end: Trends'. */
    Outlook("outlook", PanelFiller.Nivy),

    /** A month's balance day by day, and where it's heading: Balance's. */
    MonthBalance("monthBalance", PanelFiller.Nivy, PanelSlot.Month),

    /** Spending each day of a month, the average dashed: Balance's. */
    DailyBars("dailyBars", PanelFiller.Nivy, PanelSlot.Month),

    /** A month's spending added up, against the month before: Balance's. */
    Pace("pace", PanelFiller.Nivy, PanelSlot.Month),

    /** This month's spending money left each day, against an even pace: Budgets'. */
    SpendingLeft("spendingLeft", PanelFiller.Nivy),

    /** Each month's salary, split into the buckets: Budgets'. */
    SalaryBars("salaryBars", PanelFiller.Nivy),

    /** What the buckets held at each month's end: Budgets'. */
    BucketsHeld("bucketsHeld", PanelFiller.Nivy),

    /** An account's days ahead, red where its balance would close below zero: Transactions'. */
    NextDays("nextDays", PanelFiller.Nivy),

    /** An investment's value against what went into it: Transactions'. */
    AccountValue("accountValue", PanelFiller.Nivy),

    /** Savings over the next year, with and without a change in spending: What if's. */
    WhatIfSavings("whatIfSavings", PanelFiller.Nivy, PanelSlot.Change),

    /** The share of income going out over the next year, with a change in spending: What if's. */
    Pressure("pressure", PanelFiller.Nivy, PanelSlot.Change),

    /** The risk of savings dipping below a floor, at each price of a purchase: What if's. */
    Room("room", PanelFiller.Nivy, PanelSlot.Against, PanelSlot.Change),
    ;

    /** The slots of data the model gives for it; one it fills has a title, a finding and notes besides. */
    val slots: Set<PanelSlot> = uses.toSet()

    companion object {
        /** The kind [key] is the key of; null when it's none's. */
        fun of(key: String): PanelKind? = entries.firstOrNull { it.key == key }
    }
}
