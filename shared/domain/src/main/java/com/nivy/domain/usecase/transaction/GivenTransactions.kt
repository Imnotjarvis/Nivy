package com.nivy.domain.usecase.transaction

import com.nivy.data.model.Transaction
import com.nivy.data.repository.TransactionRepository

/**
 * The [transactions] a page was given as it opened, as they are now, the newest first: without those
 * deleted since, and those no longer paid, as Undo leaves them.
 */
suspend fun TransactionRepository.asTheyAreNow(transactions: List<Transaction>): List<Transaction> =
    findByIds(transactions.map { it.id }).filter { it.settled }.sortedByDescending { it.time }
