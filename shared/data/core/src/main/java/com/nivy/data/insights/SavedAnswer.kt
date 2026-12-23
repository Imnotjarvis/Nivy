package com.nivy.data.insights

import kotlinx.serialization.Serializable

/**
 * The last answer Insights got, kept on the phone to show again: its sentences as the phone wrote
 * them, amounts and all, its panels, and what it answered. Never sent anywhere, and never in a
 * backup. One kept by a version that answered with facts, without [lines], doesn't read.
 *
 * @property lines the answer in words, a sentence each, one at least: the answer itself, then what it
 * rests on.
 * @property question what was asked, or null for an overview.
 * @property period the period's words, as they were when it was asked ("Last 12 months").
 * @property grouping how the totals were grouped, a grouping's name (a day, a month or a year); ""
 * while they're put together.
 * @property askedAt when it was asked, in milliseconds since the epoch.
 * @property model the OpenRouter model that answered, its whole id.
 * @property panels the panels it showed, in order, their values written as its sentences' are.
 * @property currency the currency of every amount the payload held, for what the page writes itself
 * (a budget's spent, left or over); "" while it's put together.
 */
@Serializable
data class SavedAnswer(
    val lines: List<String>,
    val question: String?,
    val period: String,
    val grouping: String,
    val askedAt: Long,
    val model: String,
    val panels: List<SavedPanel> = emptyList(),
    val currency: String = "",
)
