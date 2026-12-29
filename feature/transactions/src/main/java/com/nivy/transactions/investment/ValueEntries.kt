package com.nivy.transactions.investment

import com.nivy.data.model.AccountValue
import com.nivy.transactions.ValueEntry

/** An account's [values], the oldest first, as its page lists them, each with what changed since the one before it. */
internal fun ValueHistory.entriesOf(values: List<AccountValue>): List<ValueEntry> {
    val updates = values.map(AccountValue::toUpdate)
    return values.mapIndexed { index, value ->
        val update = updates[index]
        val before = updates.getOrNull(index - 1)
        ValueEntry(
            value = value,
            invested = invested(update),
            since = before?.time,
            moved = if (before == null) 0.0 else (exactPutIn(update.time) - exactPutIn(before.time)).toDouble(),
            change = if (before == null) gain(update) else (exactGain(update) - exactGain(before)).toDouble(),
        )
    }
}

/** This value as an update of its account's history. */
internal fun AccountValue.toUpdate() = ValueUpdate(time = time, value = value.value, cash = cash?.value ?: 0.0)
