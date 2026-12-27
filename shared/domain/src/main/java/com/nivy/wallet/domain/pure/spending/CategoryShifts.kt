package com.nivy.wallet.domain.pure.spending

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Category
import com.nivy.wallet.utils.AmountKind
import java.time.LocalDate
import kotlin.math.abs

/**
 * How many full months the categories' change sets against as many before them: of the 6 full
 * months before the current one, the last 3 against the 3 before. Trends lists the biggest changes,
 * and Insights sends the same.
 */
const val ChangeMonths = 3

/**
 * At most this many categories are listed as changed: Trends' biggest changes, and Insights' changes
 * from one bucket to the next and over the months.
 */
const val ListedChanges = 5

/**
 * A category's monthly average of the last 3 months, the 3 before's, and the change from it; null
 * when it's new. Both averages hide by its [kind]: where only one of them says a balance too, the other and
 * the change would tell it.
 */
@Immutable
data class CategoryShift(
    val category: Category?,
    val average: Double,
    val before: Double,
    val change: Double?,
    val kind: AmountKind,
)

/**
 * The categories that changed the most: each one's monthly average over the last 3 of [months],
 * each month its days, against the 3 before, the largest moves in amount first. The purchases
 * count, bills and subscriptions with them, but not a loan's money. A month that began before
 * [trackedSince], the first paid transaction's day, is left out, as it would seem to have changed;
 * none without 6 months.
 */
fun categoryShifts(
    months: List<List<LocalDate>>,
    flows: List<Flow>,
    trackedSince: LocalDate? = null,
): List<CategoryShift> {
    val tracked = months.filter { trackedWhole(it.first(), trackedSince) }
    if (tracked.size < 2 * ChangeMonths) return emptyList()
    val before = tracked.takeLast(2 * ChangeMonths).take(ChangeMonths).flatten().toSet()
    val after = tracked.takeLast(ChangeMonths).flatten().toSet()
    val purchases = flows.filter { it.purchase && (it.day in before || it.day in after) }
    return purchases.groupBy { it.category }
        .map { (category, inCategory) ->
            val (first, last) = inCategory.partition { it.day in before }
            val was = first.sumOf { it.amount } / ChangeMonths
            val now = last.sumOf { it.amount } / ChangeMonths
            CategoryShift(
                category = category,
                average = now,
                before = was,
                change = if (was > 0) (now - was) / was else null,
                kind = last.comparedKind(first, AmountKind.Spending),
            )
        }
        .sortedByDescending { abs(it.average - it.before) }
        .take(ListedChanges)
}
