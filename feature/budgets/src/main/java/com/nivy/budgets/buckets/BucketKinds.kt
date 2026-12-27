package com.nivy.budgets.buckets

import com.nivy.wallet.ui.component.LeftOutLine
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy

/**
 * What the amounts of the buckets' panels are, to hide them by: the [salary]; the [spending], which the
 * bills and what's invested are too, as money that goes out; and the [flow], what comes from both: what's
 * set aside, the spending money and what's left of it. [OnTab], each is its own kind. An answer mixes
 * every amount, so [InAnswer] they all hide once any does.
 */
internal enum class BucketKinds(val salary: AmountKind, val spending: AmountKind, val flow: AmountKind) {
    OnTab(salary = AmountKind.Income, spending = AmountKind.Spending, flow = AmountKind.Flow),
    InAnswer(salary = AmountKind.Mixed, spending = AmountKind.Mixed, flow = AmountKind.Mixed),
    ;

    /** What a [bucket] is as the salary is split: the spending money is what the others leave of it. */
    fun of(bucket: Bucket): AmountKind = if (bucket == Bucket.SpendingMoney) flow else wentTo(bucket)

    /** What went to a [bucket] is: the spending money's is what was spent of it. */
    fun wentTo(bucket: Bucket): AmountKind = if (bucket == Bucket.SetAside) flow else spending

    /** What the amount of a [line] of what's left out is. */
    fun of(line: LeftOutLine): AmountKind = if (line.kind == AmountKind.Income) salary else spending

    /**
     * Whether what would tell the salary, what goes out of it or what's left hides, as only some amounts
     * do: every share of the salary and of the spending money, as the rest of the hundred would give one
     * back, the bars of them, and the words and the red that say whether it went over.
     */
    val hidesHints: Boolean get() = AmountPrivacy.hidesHint(flow)

    /**
     * Whether a range's charts draw only what went out: the salary hides, and with it what's set aside and
     * what's left, which could be measured against the rest.
     */
    val drawsSpendingAlone: Boolean get() = hidesHints && !AmountPrivacy.hides(spending)

    /**
     * Whether a range's charts are left out, as what went out hides while other amounts show. An answer's
     * stay, as shapes: none of its amounts shows, for its bars to be measured against.
     */
    val hidesCharts: Boolean get() = this == OnTab && AmountPrivacy.hidesHint(spending)

    /** Whether what's [left] shows as over, in red or in words: below zero, unless that hides ([hidesHints]). */
    fun showsOver(left: Double): Boolean = left < 0 && !hidesHints
}
