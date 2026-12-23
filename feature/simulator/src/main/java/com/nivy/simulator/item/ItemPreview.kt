package com.nivy.simulator.item

import androidx.compose.runtime.Immutable
import com.nivy.data.model.SimulationItemKind
import com.nivy.simulator.PlanItem
import com.nivy.simulator.financing
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.simulator.whatIf
import com.nivy.wallet.domain.pure.simulator.Financing
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import com.nivy.wallet.domain.pure.simulator.simulate
import java.time.YearMonth

/**
 * The add and edit sheet: the [draft], what it would do, the [first] month an item can fall in, and the
 * item as it was [saved], null for a new one: what's still as it was stays hidden while amounts are.
 */
@Immutable
data class ItemSheet(val draft: ItemDraft, val preview: ItemPreview?, val first: YearMonth, val saved: ItemDraft?)

/**
 * What the sheet's item would do, with the simulation's other items switched on: in [month], its
 * one-off's, or a repeating amount's month under the most pressure (its first, for money in), and
 * [shareBefore], the share of that month's money in going out without it; or a financing's loan,
 * in the simulation's currency. [month] is null too beyond five years, or with too little of the
 * past to know the months ahead.
 */
@Immutable
data class ItemPreview(val month: SimulatedMonth?, val shareBefore: Double?, val financing: Financing?)

/**
 * What [draft] would do among [items], on the months [ahead], its amounts by [factor] in the base
 * currency; null while it's missing something.
 */
fun preview(draft: ItemDraft, items: List<PlanItem>, ahead: MonthsAhead?, factor: Double?): ItemPreview? {
    val kind = draft.kind() ?: return null
    if (kind is SimulationItemKind.Financing) return ItemPreview(month = null, shareBefore = null, financing(kind, 1.0))
    val months = ahead?.months
    if (months == null || factor == null) return ItemPreview(month = null, shareBefore = null, financing = null)
    val others = items.filter { it.item.id != draft.id }.mapNotNull { it.whatIf }
    val added = whatIf(kind, factor)
    val falling = simulate(
        usual = months.filter { added.spentIn(it.month) > 0 || added.receivedIn(it.month) > 0 },
        plan = others + added,
    )
    val month = if (draft.income) falling.firstOrNull() else falling.maxByOrNull { it.share }
    return ItemPreview(
        month = month,
        shareBefore = month?.let { simulate(listOf(it.usual), others).single().share },
        financing = null,
    )
}
