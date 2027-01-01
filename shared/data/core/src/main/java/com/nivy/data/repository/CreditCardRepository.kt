package com.nivy.data.repository

import com.nivy.data.db.dao.CreditCardDao
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.repository.mapper.CreditCardMapper
import javax.inject.Inject

/** Cards that aren't valid are left out. */
class CreditCardRepository @Inject constructor(
    private val creditCardDao: CreditCardDao,
    private val mapper: CreditCardMapper,
) {
    suspend fun findAll(): List<CreditCard> =
        creditCardDao.findAll().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findById(id: CreditCardId): CreditCard? =
        creditCardDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findByAccount(accountId: AccountId): List<CreditCard> =
        creditCardDao.findByAccountId(accountId.value).mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    /**
     * Saves the [cards] of [accountId], and deletes the ones it had that aren't among them, in one
     * database transaction: a save cut short leaves the cards, and what was bought with them, as
     * they were.
     */
    suspend fun saveAccountCards(accountId: AccountId, cards: List<CreditCard>) {
        val kept = cards.map { it.id }.toSet()
        val removed = creditCardDao.findByAccountId(accountId.value)
            .filter { CreditCardId(it.id) !in kept }
            .map { it.id }
        creditCardDao.replaceCards(removed, cards.map { with(mapper) { it.toEntity() } })
    }

    suspend fun deleteAllByAccountId(accountId: AccountId): Unit = creditCardDao.deleteAllByAccountId(accountId.value)

    suspend fun deleteAll(): Unit = creditCardDao.deleteAll()
}
