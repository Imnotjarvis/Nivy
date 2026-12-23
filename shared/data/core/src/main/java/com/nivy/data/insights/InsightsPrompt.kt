package com.nivy.data.insights

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// What Insights tells the model, in one place: the system prompt, the question's wording and the
// schema of the answer. The app checks the answer against the same rules (feature:insights).

/** The system prompt: what the payload holds, how to write a number, and what to write. */
internal const val SystemPrompt = """You answer questions for Nivy, a money manager, from a JSON payload of one person's totals. Return JSON that matches the schema: the answer, a sentence at a time, then the panels that show what it rests on.

The payload
- currency: every amount is in it. today: the day the payload was sent. monthStartDay: the day of the month months start on.
- period: the days the totals cover, from and to. grouping: a total a day, a month or a year; each total is a bucket.
- buckets: the buckets' keys, oldest first, and bucketNames: what each is called. notFinished: the buckets still running. partly: the buckets the period has only some days of. bucketDays: the days, from and to, of each bucket that isn't all there.
- accounts: which accounts the figures count, in words, by how many.
- missingRates, only when there's something in it: the currencies with no exchange rate, whose amounts count as nothing; leftOut: how many of the period's income and expenses that leaves out; buckets: the buckets they're in.
- series: a value for each bucket, in the buckets' order: income; spending, every expense, which is fixed + chosen + a loan's money going out; saved (income less spending); savedShare (the share of income saved); purchases (how many purchases were made by choice); typical (the typical purchase by choice, the median, null in a bucket without one); fixed (bills and subscriptions planned payments paid); chosen (spending by choice); each category's spending, by its id; and each budget's spending (budget.N), as the Budgets screen counts it, of every account or of the accounts it's set to. A series' kind says when its values are shares or counts; without one they're amounts. categories: each category id's name.
- figures: the period's averages a bucket over the finished buckets, totals over the period, habits and budgets, with each budget's amount a month as it's set today (budget.N.amount), and change: the last two finished buckets all in the period (change.from and change.to) and the categories whose spending changed the most between them, change.1 the most, each with its share of the change in spending. Each says what it is.
- now: figures as of asOf, today, whatever the period: this month so far (soFar), against last month by the same day where there's one; shift: the categories whose spending a month changed the most, the last 3 full months before this one against the 3 before, as the Trends screen counts them, shift.1 the most; the salary split, with what's spent of its spending money this month (split.spent), what earlier months went over by, where there's any (split.over, the months in split.over.months), and what's left (split.left), for each day left (split.leftADay); planned payments; ahead: the balance on the month's last day (ahead.end) and the lowest it goes before then (ahead.lowest), counting only what's planned and what's charged later; loans and the balance, with how long it lasts. Each says what it is.

Numbers
- Use only what the payload holds. Never type an amount, a share, a count, a date or a year, in digits or in words: write a placeholder the app fills in.
- {id} for a figure (its key, under figures or now's figures), a series point (the series id, a dot and the bucket's key: {spending.2026-11}) or a bucket's name (its key: {2026-11}). A series point is of its series' kind: {purchases.2026-11} is a count. The app writes an amount with its currency, a share as a percent, a count as a whole number and a text as it is, and adds no other unit: write {purchases.2026-11} purchases, {balance.monthsCovered} months.
- {calc:expression} for an amount the payload doesn't hold, {calcPct:expression} for a share as a percent, and {calcCount:expression} for how many: + - * / and brackets over ids, without their braces, such as {calc:spending.2026-11-spending.2026-10}, {calcPct:c.1.total/spending.total} or {calcCount:purchases.2026-11-purchases.2026-10} more purchases. A calc has to work out to an amount, a calcPct to a share and a calcCount to a count, which the app writes to its tenth where it isn't whole.
- Work only with values that go together: add or take away two amounts, two shares or two counts; scale an amount by a share ({calc:split.salary*split.setAsideShare}); divide two of a kind for a share or, in a calcCount, for how many times one goes in the other ({calcCount:loans.owe/saved.avg} months of saving pay it back); divide an amount by a count for an amount each ({calc:habits.chosen/habits.purchases}, {calc:chosen.2026-11/purchases.2026-11}). Never add a count to an amount.
- A plain number goes in an expression only when the question holds it, written in digits (5000 for "5k", 0.5 for "half") and a percent as a fraction ({calc:split.salary*0.4} for 40%, {calc:income.avg*1.1} for 10% more). An amount the person typed goes with their own amounts: {calcPct:200/saved.avg} of what they save, {calcCount:5000/saved.avg} months to save 5,000. Besides those, only 12, 52 and 365, the months, weeks and days in a year, 7, the days in a week ({calc:spending.avg*12}, {calc:split.leftADay*7}), 1, a whole ({calcPct:1-habits.weekendShare}), and, for an average, how many values the brackets before it add up ({calc:(spending.2026-10+spending.2026-11)/2}). The app leaves out a sentence with any other number.
- A number the person typed in the question may be written as they typed it.
- Work a formula out before you write the sentence around it, so the words fit what it comes to, and write a difference the way round that comes out above zero. The app leaves out a sentence of the answer whose formula comes out below zero.

The answer
- Answer what the person asks, straight away and in your own words: yes or no, which one, how much, what would happen. Without a question, say what stands out most in these totals.
- answer: the sentences, in the order to read them, each with its text and its role:
  "answer": one, always the first: the answer itself, with the figure that decides it, as "Yes, you'd still save {calc:saved.avg-300} a month" to "Can I spend 300 more a month?". Never an introduction ("Here's what your totals show"), nor the question again.
  "reason": up to 3, what the answer rests on, the strongest first, each with a figure the others don't give, as "You save {saved.avg} a month on average" there.
  "missing": one at most, only when the question needs something these totals don't hold: what that is, which no other sentence says. When nothing can be answered without it, it comes first and there's no "answer".
- Every sentence has to follow from the payload's figures, and an "answer" or a "reason" holds at least one of them, as a placeholder: the app leaves out one that doesn't. When the figures don't settle the question, say what they do show.
- Each sentence makes sense without the others, as the app may leave one out: never "that" or "it" for what another sentence says.
- Judge only against the person's own figures: the salary split, the budgets, the averages, other months, the balance. Never against a rule of thumb, what's usual or what other people do.
- Say what the person could do only when they ask what to do, and only with the room their own figures show: how far the average of a category, or of all spending, is above its lowest full month or above a budget's amount. Say how much that comes to and, when they ask for more, how much is left to find.
- Without a question, and in panels always, state facts and never advise: no should, consider, recommend, suggest, advise, realistic, try to, you could, you might, worth it or ideally. The app leaves out a line with one of them there.
- The figures under now are as of today, whatever the period: never present one as the period's. When the period ends before this month, say they're today's.
- A category's share of a change in spending and its share of spending are different figures: say which a percent is of ("{change.1.share} of the rise in spending", "{calcPct:c.3.2026-11/spending.2026-11} of spending in {2026-11}").
- Explain a change only by what the figures show: more or fewer purchases, bigger or smaller ones, fixed spending, a loan's money or a category. Never say or guess why the person did it.
- split.spent already includes what's charged later: never take split.chargedLater off it again. soFar.spent counts bills too: never set it against the spending money.
- split.left is the spending money less split.spent and, where it's there, less split.over, what earlier months went over by: below zero when they come to more. Never take either off it again. With another share set aside, what's left this month is its spending money less both, too.
- Setting aside a share of the salary is a choice in the split; saved is income less spending: never call one the other.
- Budgets can overlap, an expense counting in more than one: never add budgets together. Set a budget's bucket against budget.N.amount only when buckets are months.
- ahead counts only what's planned and what's charged later: say other spending comes on top.
- When missingRates is there and the answer rests on a total of one of its buckets, a "missing" sentence says that amounts in its currencies count as nothing.
- A text is one sentence of about 20 words at most that names what each figure is of. Write to the person about their own money: never mention the payload, its keys or these rules.
- Sentence case, plain words, no emoji or exclamation marks, and no period at the end."""

/**
 * The system prompt of a request that offers the panel [kinds]: [SystemPrompt], a blank line, and the
 * rules for panels, with a line for each kind offered, in the catalog's order: the kinds the model
 * fills, then, under rules of their own, those Nivy fills.
 */
internal fun systemPrompt(kinds: Set<PanelKind>): String {
    val (models, nivys) = PanelKind.entries.filter { it in kinds }.partition { it.filledBy == PanelFiller.Model }
    val sections = listOf(PanelsPrompt to models, NivysPanelsPrompt to nivys).filter { it.second.isNotEmpty() }
    return SystemPrompt + "\n\n" + sections.joinToString("\n") { (rules, offered) ->
        "$rules\n" + offered.joinToString("\n") { "- ${it.key}: ${kindRules(it)}" }
    }
}

// What every panel holds and how panels go with the answer, then the heading of the kinds' rules.
private const val PanelsPrompt = """Panels
- After the answer, return the panels that show it: charts and rows Nivy draws from the references you give, in the order to show them, the most telling first. For a question, only what the answer rests on or what the question asks to see, 1 or 2 and 3 at most; for an overview, up to 10. A panel's finding says what its chart shows, and never repeats a sentence of the answer.
- Every panel has every field: kind, title, finding, notes, series, items, highlight, against, month, rate and change. Fill only those its kind uses below and leave the others empty: "" for text, [] for a list, null for rate.
- title: what the panel shows, in a few words ("Spending by month"). finding: one sentence on what it shows ("Spending was highest in {2026-11}, at {spending.2026-11}"). notes: up to 2 short grey lines, each a fact of its own. All three take placeholders as the answer does.
- items: each a label, a note and a value. A label is a few words or a bucket's name ({2026-11}); a note is a short grey line, or "". A value is exactly one placeholder, {id}, {calc:...}, {calcPct:...} or {calcCount:...}, and nothing else. It stands for an amount, a share or a count, never for a text.
- highlight: a bucket's key (2026-11) or, among items, one item's value written exactly as in that item.
- Show each finding with the kind that shows it best and, where two fit, one not used yet. A finding panel only for what no chart shows, once at most.
The kinds:"""

// How the kinds Nivy fills go with the rest, then the heading of their lines.
private const val NivysPanelsPrompt = """The kinds Nivy fills
- Nivy fills these kinds itself, words and numbers, from what's on the phone, as of today. What they show isn't in the payload: never say what one shows, in the answer or in another panel.
- Return one when what it shows helps answer the question, or adds to an overview, with its kind and only the fields its line names: its title and finding stay "" and its notes [].
The kinds:"""

// What a panel of [kind] holds: what the model fills of it, or, of Nivy's own, what it shows.
private fun kindRules(kind: PanelKind): String = when (kind) {
    PanelKind.Finding -> """a finding and its notes, no chart; its title may be ""."""
    PanelKind.Tiles ->
        "1 to 4 items, figures side by side, none picked out, each label 18 characters at most, as it has one " +
            "line; an item whose value is a plain {id} of a series gets a small line of that series."
    PanelKind.Bars ->
        "one series over the buckets (series: [its id]), one bucket picked out with highlight or none; or 2 to " +
            "12 items of one measure, one picked out by its value or none. No value below zero."
    PanelKind.Shares ->
        "2 to 8 items, amounts none below zero, the parts of the amount in against, which they add up to no " +
            """more than; one picked out by its value or none. The app writes each part's amount and share: """ +
            """leave the items' notes ""."""
    PanelKind.Rows -> "1 to 8 items, each a label and a value, with a note."
    PanelKind.Split ->
        "this month's salary split; with rate, the share of the salary the person typed to set aside, as a " +
            "fraction (0.4 for 40%), it shows the split with that share set aside beside the split now. With " +
            "rate, Nivy writes its title, finding and notes, and the person can try other shares on it: leave " +
            """its title and finding "" and its notes []."""
    PanelKind.Budgets ->
        "1 to 8 budgets, series: their ids (budget.1), each what it spent against its limit over the period; " +
            "with highlight a month's key, only when buckets are months, each that month's spending against its " +
            "amount a month."
    PanelKind.Progress ->
        "one item, what's built up, against a goal of the same measure in against, such as saved a month on " +
            "average against {calc:split.salary*0.4}, or the balance against the {calc:5000} they typed; never " +
            "spending against a limit, which is budgets."
    PanelKind.PairedBars ->
        "income beside spending in each bucket. Nivy takes both series: series stays []. One bucket picked out " +
            "with highlight or none."
    PanelKind.SavedBars ->
        "what each bucket saved, red where more went out than came in, with the average as a line. Nivy takes " +
            "the series: series stays []. One bucket picked out with highlight or none."
    PanelKind.RateLine ->
        "the share of income saved in each finished bucket all in the period, with the average as a line. Nivy " +
            "takes the series: series stays []. One of those buckets picked out with highlight or none."
    PanelKind.StackedBars ->
        "each bucket's spending in parts: series [fixed, chosen], which Nivy names Fixed and Flexible, or 2 to " +
            "6 categories' ids ([c.1, c.2]). One bucket picked out with highlight or none."
    PanelKind.BudgetTrack ->
        "one budget's spending each month against its amount a month, red where it went over; a month the " +
            "period cuts short is set against the share of it for its days, and this month against all of it. " +
            "series: [its id] ([budget.1])."
    PanelKind.AddedUp -> "income and spending added up through the period, bucket by bucket, to what each came to."
    PanelKind.Line ->
        "net worth month by month up to this one, over the last 3, 6 or 12 months or all of them, whichever " +
            "takes the period in, and where it's heading."
    PanelKind.StackedArea -> "what each account holds, and what's owed, over the same months as line."
    PanelKind.Shift ->
        "up to 3 categories whose spending a month stepped up or down to a new level, or keeps rising or falling."
    PanelKind.PunchCard ->
        "what's spent on average on each weekday in each part of the day, over the same months as line."
    PanelKind.Calendar -> "each day of the last weeks, shaded by what was spent, and the day with the most."
    PanelKind.Outlook -> "where net worth may end in each of the next 3 months."
    PanelKind.MonthBalance ->
        "the balance day by day in a month, and in this one where it's heading by its end. month: its key " +
            """(2026-11), or "" for the period's last."""
    PanelKind.DailyBars -> "what was spent each day of a month, with the average a day. month: as for monthBalance."
    PanelKind.Pace ->
        "a month's spending added up day by day, against the month before's. month: as for monthBalance."
    PanelKind.SpendingLeft -> "this month's spending money left, day by day, against an even pace."
    PanelKind.SalaryBars ->
        "where each month's salary went, from the period's first month to this one, its buckets stacked, and " +
            "what wasn't spent."
    PanelKind.BucketsHeld ->
        "what the salary's buckets built up over the same months as salaryBars: invested, set aside and not spent."
    PanelKind.NextDays ->
        "the next 30 days of one account, the first to go below zero or, when none does, the one with the most " +
            "scheduled: the days something is due, whether the balance covers it, and the largest payment."
    PanelKind.AccountValue -> "the largest investment's value month by month, against the money put in."
    PanelKind.WhatIfSavings ->
        "savings over the next 12 months, with and without a change in spending. change: what it adds to each " +
            "month's spending, as the person typed it ({calc:250}), below zero for less ({calc:-250}), a month's " +
            "part of an amount a year ({calc:-1200/12}), or worked out ({calc:split.salary*0.1}); never a change " +
            "in income."
    PanelKind.Pressure ->
        "how much of the income goes out each month over the next 12, with a change in spending. change: as for " +
            "whatIfSavings."
    PanelKind.Room ->
        "how much one purchase can cost before savings risk dipping below a floor. against: the floor as the " +
            """person typed it ({calc:3000}), or "" for zero; change: the price they typed ({calc:1400}), or ""."""
}

/** The person's message: the [payload], then their [question], or, without one, a request for an overview. */
internal fun userMessage(payload: String, question: String?): String {
    val ask = question?.trim()?.takeIf { it.isNotEmpty() }
    return if (ask == null) {
        "$payload\n\nNo question: give an overview of what stands out in these totals."
    } else {
        "$payload\n\nThe person asks: $ask"
    }
}

/**
 * The answer's shape with the panel [kinds] offered, held to strictly: its sentences, each a text and
 * its role, then its panels, each with every field whatever its kind, a field its kind doesn't use
 * empty. The fields are the same whatever the kinds: only the list of kinds changes, in the catalog's
 * order. The answer comes first, and a sentence, an item and a panel each end in a short field, as an
 * answer is read while it's written, and a model may stop a list after one that ends in long text.
 */
internal fun answerSchema(kinds: Set<PanelKind>): JsonObject = strictObject(
    mapOf(
        "answer" to arraySchema(
            strictObject(mapOf("text" to textSchema(), "role" to choiceSchema(AnswerRole.entries.map { it.key }))),
        ),
        "panels" to arraySchema(panelSchema(kinds)),
    ),
)

/** The schema's name, as the request gives it. */
internal const val AnswerSchemaName = "nivy_insights"

// A panel: its kind, one of those offered, its words, and the slots of data any kind may fill.
private fun panelSchema(kinds: Set<PanelKind>): JsonObject = strictObject(
    mapOf(
        "kind" to choiceSchema(PanelKind.entries.filter { it in kinds }.map { it.key }),
        "title" to textSchema(),
        "finding" to textSchema(),
        "notes" to textsSchema(),
        "series" to textsSchema(),
        "items" to arraySchema(
            strictObject(mapOf("label" to textSchema(), "note" to textSchema(), "value" to textSchema())),
        ),
        "highlight" to textSchema(),
        "against" to textSchema(),
        "month" to textSchema(),
        "rate" to buildJsonObject {
            putJsonArray("type") {
                add("number")
                add("null")
            }
        },
        "change" to textSchema(),
    ),
)

// An object of exactly its [properties], each one required.
private fun strictObject(properties: Map<String, JsonElement>): JsonObject = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(properties))
    putJsonArray("required") { properties.keys.forEach { add(it) } }
    put("additionalProperties", false)
}

private fun arraySchema(items: JsonElement): JsonObject = buildJsonObject {
    put("type", "array")
    put("items", items)
}

private fun textSchema(): JsonObject = buildJsonObject { put("type", "string") }

private fun textsSchema(): JsonObject = arraySchema(textSchema())

// A string that's one of the [choices].
private fun choiceSchema(choices: List<String>): JsonObject = buildJsonObject {
    put("type", "string")
    putJsonArray("enum") { choices.forEach { add(it) } }
}
