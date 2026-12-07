package com.nivy.transaction

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** What the toolbar's menu does with the transaction, each taking it out of the editor. */
internal enum class EditorAction { Duplicate, Repeat, QuickAdd, PlanIt }

/**
 * The toolbar menu's items, in their order: a copy of a saved transaction; a planned payment that
 * repeats it and a quick add that adds it again, once it's saved and paid in no plan and no loan;
 * a planned payment instead, for one without a date yet that isn't planned.
 */
internal fun editorActions(
    saved: Boolean,
    repeatable: Boolean,
    canBecomePlanned: Boolean,
): ImmutableList<EditorAction> =
    buildList {
        if (saved) add(EditorAction.Duplicate)
        if (repeatable) addAll(listOf(EditorAction.Repeat, EditorAction.QuickAdd))
        if (canBecomePlanned) add(EditorAction.PlanIt)
    }.toImmutableList()
