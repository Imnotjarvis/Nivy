package com.nivy.budgets.insights

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.budgets.buckets.BucketKinds
import com.nivy.budgets.buckets.DaysLeftText
import com.nivy.budgets.buckets.InAllLeft
import com.nivy.budgets.buckets.LeftAmount
import com.nivy.budgets.buckets.LeftChart
import com.nivy.budgets.buckets.LeftLabels
import com.nivy.budgets.buckets.LeftNotes
import com.nivy.budgets.buckets.daysLegend
import com.nivy.budgets.range.SalaryWentPanel
import com.nivy.budgets.range.SoFarPanel
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.component.todayLabel
import com.nivy.wallet.utils.HalfCent
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.unbroken
import kotlin.math.abs

// The Budgets tab's panels in an answer: its own charts, rows and notes over what the answer kept,
// standing still, each with its finding. An answer mixes every amount: they all hide once any does
// (BucketKinds.InAnswer), and while only some are hidden no finding says that anything was left, or over.

/** What the buckets built up, as Buckets so far draws it, all of it since when as its finding. */
@Composable
internal fun LentBucketsHeld(shown: BucketsHeldShown) {
    SoFarPanel(shown.soFar, shown.times, shown.currency, wholeNotes = true, kinds = BucketKinds.InAnswer) {
        if (!BucketKinds.InAnswer.hidesHints) FindingUnderRows(builtUpText(shown))
    }
}

/** Where each month's salary went, as Where the salary went draws it, what isn't spent of it as its finding. */
@Composable
internal fun LentSalaryBars(shown: SalaryBarsShown) {
    SalaryWentPanel(shown.went, shown.times, shown.currency, wholeNotes = true, kinds = BucketKinds.InAnswer) {
        if (!BucketKinds.InAnswer.hidesHints) FindingUnderRows(notSpentText(shown))
    }
}

/**
 * The month's spending money left, as Spending money left draws it: its own, or, while what earlier
 * months didn't spend carries over, all there is in all, with its own under it. The day it's worked
 * out on is always marked under the chart, an end near it giving way: its date tells it once it
 * isn't today.
 */
@Composable
internal fun LentSpendingLeft(shown: SpendingLeftShown) {
    val byDay = shown.byDay
    val carry = shown.carry
    val kinds = BucketKinds.InAnswer
    ChartPanel(
        title = stringResource(R.string.buckets_spending_money_left),
        legend = { DaysLeftText(daysLegend(daysLeft = byDay.days - byDay.elapsed)) },
    ) {
        if (carry != null) {
            InAllLeft(shown.left, shown.free, carry, reading = null, currency = shown.currency, kinds = kinds)
        } else {
            LeftAmount(shown.left, shown.currency, kinds)
            Spacer(Modifier.height(4.dp))
            ContextNote(stringResource(R.string.buckets_of_this_month, keptAmount(shown.free, shown.currency)))
        }
        Spacer(Modifier.height(20.dp))
        LeftChart(byDay)
        LeftLabels(byDay, today = todayLabel(byDay.lastSoFar), endsGiveWay = true)
        LeftNotes(shown.pace, shown.chargedLater, shown.currency, thisMonth = carry != null, kinds = kinds)
    }
}

/** All the buckets built up, "5,016.60 EUR built up since June"; none of a total at or below zero. */
@Composable
@ReadOnlyComposable
internal fun builtUpText(shown: BucketsHeldShown): String? {
    val total = shown.soFar.total.takeIf { it >= HalfCent } ?: return null
    return stringResource(
        R.string.insights_built_up_since,
        keptAmount(total, shown.currency),
        monthLabel(shown.since).unbroken(),
    )
}

/**
 * What isn't spent of all the salary, "816.60 EUR of 12,000.00 EUR not spent so far", or how far what
 * was spent went over it; none when the two come out even, to the cent.
 */
@Composable
@ReadOnlyComposable
internal fun notSpentText(shown: SalaryBarsShown): String? {
    val amount = shown.went.notSpent.amount
    val written = keptAmount(abs(amount), shown.currency)
    return when {
        abs(amount) < HalfCent -> null
        amount < 0 -> stringResource(R.string.insights_salary_over, written)
        else -> stringResource(
            R.string.insights_salary_not_spent,
            written,
            keptAmount(shown.went.salary, shown.currency),
        )
    }
}

// A panel's finding, 16 dp under its rows; nothing without one.
@Composable
private fun FindingUnderRows(text: String?) {
    if (text == null) return
    Spacer(Modifier.height(16.dp))
    PanelNote(text)
}
