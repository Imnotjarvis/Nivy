package com.nivy.wallet.ui.edit.core

/** What a new plan or quick add is asked for, in this order; a quick add has no schedule. */
enum class NewItemStep { Type, Amount, Category, Schedule, Title }

/**
 * What a new item's editor asks for, one thing after the other in the steps' order: only what the item
 * lacks. A step that's done isn't asked for again, though it was left empty, as a category or a quick add's
 * amount can be; one that was only closed is, after the next that's done.
 */
class NewItemSteps {
    private val done = mutableSetOf<NewItemStep>()

    /** What's asked for next, of what the item [lacks]; null when that's nothing. */
    fun next(lacks: (NewItemStep) -> Boolean): NewItemStep? =
        NewItemStep.entries.firstOrNull { it !in done && lacks(it) }

    /**
     * What's asked for once [step] is done. After the type, it's the amount or nothing: the type can be
     * changed at any time.
     */
    fun after(step: NewItemStep, lacks: (NewItemStep) -> Boolean): NewItemStep? {
        done += step
        return next(lacks).takeIf { step != NewItemStep.Type || it == NewItemStep.Amount }
    }
}
