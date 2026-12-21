package com.nivy.data.insights

/**
 * A slot of data a panel of Insights' answer fills, by references to the payload that was sent.
 * Every panel has a title, a finding and up to two notes besides; a slot its kind doesn't use is
 * left empty.
 */
enum class PanelSlot {
    /** Series, by their ids as the payload names them: "spending", "c.3", "budget.1". */
    Series,

    /** Figures, each a label, one value and a note. */
    Items,

    /** What's picked out: a bucket, by its key, or one of the items, by its value. */
    Highlight,

    /** What a value is set against, one value: the whole of shares, a goal, a target or a floor. */
    Against,

    /** A month, YYYY-MM. */
    Month,

    /** A share as a fraction, 0.4 for 40%, one the question holds. */
    Rate,

    /** What a What if kind adds a month, one amount. */
    Change,
}

/**
 * A kind of panel Insights' answer can hold: one of the charts or rows Nivy draws, chosen by the
 * model, filled from references to the payload that was sent, and drawn by the app. Each has its
 * [key], as the answer and the schema write it, and the [slots] of data it fills; an answer's panels
 * all have the same fields, whatever their kind, so only the kinds offered change the schema. The
 * shared components' kinds come first ([InSharedComponents]). A kind Insights doesn't draw yet keeps
 * the slots it's expected to use, which may change once it does: the app only ever offers the kinds
 * it draws.
 */
enum class PanelKind(val key: String, vararg uses: PanelSlot) {
    /** A finding and up to two grey lines. Drawn today by the shared `PanelNote` and `ContextNote`. */
    Finding("finding"),

    /** Up to 4 figures, each with a label, a note and a sparkline. Drawn today by the shared `StatTiles`. */
    Tiles("tiles", PanelSlot.Items),

    /**
     * One measure across buckets or items, one bar picked out. Drawn today by the shared
     * `LabeledBars`.
     */
    Bars("bars", PanelSlot.Series, PanelSlot.Items, PanelSlot.Highlight),

    /** Parts of a whole, each to a tenth of a percent. Drawn today by the shared `ShareRows`. */
    Shares("shares", PanelSlot.Items, PanelSlot.Highlight, PanelSlot.Against),

    /**
     * Named values, each with a note. Drawn by Insights' `AnswerRow`: the name whole, the value
     * beside it or under it, the note under them, nothing cut at any text size.
     */
    Rows("rows", PanelSlot.Items),

    /**
     * The salary split now, and at a share set aside as asked. Drawn by the shared `SplitBar` and
     * Insights' `AnswerRow`, a row for each bucket with its dot.
     */
    Split("split", PanelSlot.Rate),

    /** What each budget spent against its limit, red past it. Drawn today by the shared `BudgetRow`. */
    Budgets("budgets", PanelSlot.Series, PanelSlot.Highlight),

    /** How far a value is to a goal. Drawn today by the shared `ProgressBar`. */
    Progress("progress", PanelSlot.Items, PanelSlot.Against),

    /** A level month by month, with its likely course ahead. Drawn today by Trends' `NetWorthChart`. */
    Line("line", PanelSlot.Series, PanelSlot.Highlight),

    /** Income beside spending, bucket by bucket. Drawn today by Trends' `PairedBars`. */
    PairedBars("pairedBars", PanelSlot.Series, PanelSlot.Highlight),

    /** What each bucket saved, the average dashed. Drawn today by Trends' `SavedBars`. */
    SavedBars("savedBars", PanelSlot.Series, PanelSlot.Highlight),

    /** A share bucket by bucket, the average dashed. Drawn today by Trends' `RateLine`. */
    RateLine("rateLine", PanelSlot.Series, PanelSlot.Highlight),

    /** Each bucket in parts, fixed and chosen or categories. Drawn today by Trends' `StackedBars`. */
    StackedBars("stackedBars", PanelSlot.Series, PanelSlot.Highlight),

    /** What each account held at each month's end. Drawn today by Trends' `StackedArea`. */
    StackedArea("stackedArea", PanelSlot.Series, PanelSlot.Highlight),

    /** A category's step to a new level, or a steady drift. Drawn today by Trends' `ShiftChart`. */
    Shift("shift", PanelSlot.Series),

    /** Spending by weekday and part of the day. Drawn today by Trends' `PunchCard`. */
    PunchCard("punchCard"),

    /** The last weeks' days, shaded by what was spent. Drawn today by Trends' `CalendarGrid`. */
    Calendar("calendar"),

    /**
     * Where the months ahead may end, and the risk under a target. Drawn today by Trends'
     * `RidgesChart` and `FaceChart`.
     */
    Outlook("outlook", PanelSlot.Against),

    /**
     * A month's balance day by day, planned payments dashed. Drawn today by Balance's
     * `MonthBalanceChart`.
     */
    MonthBalance("monthBalance", PanelSlot.Month),

    /** Spending each day of a month, the average dashed. Drawn today by Balance's `DailyBars`. */
    DailyBars("dailyBars", PanelSlot.Series, PanelSlot.Highlight),

    /** A month's spending added up, against the month before. Drawn today by Balance's `PaceChart`. */
    Pace("pace", PanelSlot.Month),

    /** Spending money left each day, against an even pace. Drawn today by Budgets' `LeftChart`. */
    SpendingLeft("spendingLeft"),

    /** The salary split in one bar. Drawn today by Budgets' `BucketsBar`. */
    BucketsBar("bucketsBar"),

    /** Each month's salary, split into the buckets. Drawn today by Budgets' `SalaryBars`. */
    SalaryBars("salaryBars", PanelSlot.Highlight),

    /** A budget month by month, red past its limit. Drawn today by Budgets' `TrackBars`. */
    BudgetTrack("budgetTrack", PanelSlot.Series, PanelSlot.Highlight),

    /** What the buckets held at each month's end. Drawn today by Budgets' `SoFarBars`. */
    BucketsHeld("bucketsHeld", PanelSlot.Highlight),

    /**
     * Income and spending added up through a period, against the one before. Drawn today by
     * Transactions' `AddedUpLines`.
     */
    AddedUp("addedUp", PanelSlot.Series),

    /**
     * The days ahead, red where the balance would close below zero. Drawn today by Transactions'
     * `DayStrip`.
     */
    NextDays("nextDays"),

    /** An investment's value against what went into it. Drawn today by Transactions' `ValueLines`. */
    AccountValue("accountValue"),

    /** Savings over the years, with and without a change. Drawn today by What if's `SavingsChart`. */
    WhatIfSavings("whatIfSavings", PanelSlot.Change),

    /**
     * A month's spending against its money in, with what a change adds. Drawn today by What if's
     * `PressureMeter` and `PressureBars`.
     */
    Pressure("pressure", PanelSlot.Change),

    /** The risk of dipping below a floor, at each amount. Drawn today by What if's `RoomChart`. */
    Room("room", PanelSlot.Against),
    ;

    /** The slots of data it fills, besides the title, the finding and the notes every kind has. */
    val slots: Set<PanelSlot> = uses.toSet()

    companion object {
        /** The kinds the shared components draw, the catalog's first 8. */
        val InSharedComponents: Set<PanelKind> = setOf(Finding, Tiles, Bars, Shares, Rows, Split, Budgets, Progress)

        /** The kind [key] is the key of; null when it's none's. */
        fun of(key: String): PanelKind? = entries.firstOrNull { it.key == key }
    }
}
