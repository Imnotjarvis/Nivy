package com.nivy.insights.scene

import com.nivy.data.insights.SavedLink
import com.nivy.domain.usecase.insights.CategorySpending
import com.nivy.domain.usecase.insights.InsightsPayload
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a [link] of an answer opens, over the payload that was sent: a category's expenses, or every one's, in one
 * of its buckets, or over its whole period, in the [period]'s words; never a day after today. Null for a
 * screen, a category or a bucket that isn't one, for days still to come, and where nothing was spent. The link to
 * every category's has no title: the page that draws it has the word for them.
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
    // In that bucket, or in all of them; in none for a key that isn't one's.
    val spent = (category?.values ?: spending)
        .filterIndexed { index, _ -> key == null || buckets[index].key == key }
        .sum()
    if (spent <= 0.0 || from.isAfter(to)) return null
    return SavedLink(
        title = category?.name.orEmpty(),
        period = bucket?.name ?: period,
        from = from,
        to = to,
        category = category?.category?.value?.toString(),
        everyCategory = category == null,
    )
}

// A category's id or a bucket's key, also in the braces models write around one now and then, or with no quotes, as a
// year's; null for none. Anything else there is as it's written, which is no one's.
private fun JsonObject.key(name: String): String? = get(name)?.takeUnless { it is JsonNull }
    ?.let { (it as? JsonPrimitive)?.content ?: it.toString() }
    ?.trim()?.removeSurrounding("{", "}")?.ifEmpty { null }
