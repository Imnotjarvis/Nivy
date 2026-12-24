package com.nivy.insights.scene

import com.nivy.data.insights.SavedLink
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsPayload
import kotlinx.serialization.json.JsonObject

/**
 * What a [link] of an answer opens, over the payload that was sent: a category's expenses, or every one's, in one
 * of its buckets, or over its whole period, in the [period]'s words; never a day after today. Null for a
 * screen, a category or a bucket that isn't one, and for days still to come. The link to every category's has
 * no title: the page that draws it has the word for them.
 */
internal fun InsightsPayload.opened(link: JsonObject, period: String): SavedLink? {
    val event = (link["opens"] as? JsonObject)?.get("event") as? JsonObject
    val context = event?.get("context") as? JsonObject ?: return null
    return when (context.string("screen")) {
        "category" -> categories.firstOrNull { it.id == context.key(Id) }?.let { expenses(it, context, period) }
        "spending" -> expenses(null, context, period)
        else -> null
    }
}

// The expenses of a [category], or with null of every one, in the bucket the [context] has, or over the period.
private fun InsightsPayload.expenses(category: CategorySpending?, context: JsonObject, period: String): SavedLink? {
    val key = context.key("bucket") ?: context.key("month")
    val bucket = buckets.firstOrNull { it.key == key }
    val from = bucket?.first ?: this.period.first
    val to = minOf(bucket?.last ?: this.period.last, today)
    if ((key != null && bucket == null) || from.isAfter(to)) return null
    return SavedLink(
        title = category?.name.orEmpty(),
        period = bucket?.name ?: period,
        from = from,
        to = to,
        category = category?.category?.value?.toString(),
        everyCategory = category == null,
    )
}

// A category's id or a bucket's key, also in the braces models write around one now and then; null for none.
private fun JsonObject.key(name: String): String? =
    string(name)?.trim()?.removeSurrounding("{", "}")?.ifEmpty { null }
