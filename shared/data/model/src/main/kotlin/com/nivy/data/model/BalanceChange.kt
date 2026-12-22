package com.nivy.data.model

import java.time.Instant
import java.util.UUID

/** What a transaction moved an account's balance by, [amount], and when: in the account's currency, out below zero. */
data class BalanceChange(val accountId: UUID, val time: Instant, val amount: Double)
