package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nivy.data.db.entity.CreditCardEntity
import java.util.UUID

@Dao
interface CreditCardDao {
    @Query("SELECT * FROM credit_cards ORDER BY name COLLATE NOCASE")
    suspend fun findAll(): List<CreditCardEntity>

    @Query("SELECT * FROM credit_cards WHERE id = :id")
    suspend fun findById(id: UUID): CreditCardEntity?

    @Query("SELECT * FROM credit_cards WHERE accountId = :accountId ORDER BY name COLLATE NOCASE")
    suspend fun findByAccountId(accountId: UUID): List<CreditCardEntity>

    @Upsert
    suspend fun saveMany(values: List<CreditCardEntity>)

    /**
     * Deletes the card. What was bought with it stays on the date it was charged, as a plain
     * expense, and so does a transfer, which keeps when it was made, as the account it went to has
     * the money from then; its planned payments, its quick adds, the apps and cards that paid
     * with it and the payments read from notifications stay, paid from the account.
     */
    @Transaction
    suspend fun deleteById(id: UUID) {
        unlinkTransactions(id)
        unlinkPlannedPaymentRules(id)
        unlinkQuickAdds(id)
        unlinkPaymentSources(id)
        unlinkPaymentNotifications(id)
        deleteCreditCardRow(id)
    }

    /** Deletes the [removed] cards, as [deleteById] does, and saves [cards]: all of it, or none. */
    @Transaction
    suspend fun replaceCards(removed: List<UUID>, cards: List<CreditCardEntity>) {
        removed.forEach { deleteById(it) }
        saveMany(cards)
    }

    @Query(
        "UPDATE transactions SET creditCardId = NULL, chargeShift = 0, " +
            "purchaseDateTime = CASE WHEN type = 'TRANSFER' THEN purchaseDateTime END " +
            "WHERE creditCardId = :id"
    )
    suspend fun unlinkTransactions(id: UUID)

    @Query("UPDATE planned_payment_rules SET creditCardId = NULL WHERE creditCardId = :id")
    suspend fun unlinkPlannedPaymentRules(id: UUID)

    @Query("UPDATE quick_adds SET creditCardId = NULL WHERE creditCardId = :id")
    suspend fun unlinkQuickAdds(id: UUID)

    @Query("UPDATE payment_sources SET creditCardId = NULL WHERE creditCardId = :id")
    suspend fun unlinkPaymentSources(id: UUID)

    @Query("UPDATE payment_notifications SET creditCardId = NULL WHERE creditCardId = :id")
    suspend fun unlinkPaymentNotifications(id: UUID)

    @Query("DELETE FROM credit_cards WHERE id = :id")
    suspend fun deleteCreditCardRow(id: UUID)

    /**
     * Deletes the cards of an account that's deleted with all it holds. Only the apps and cards that
     * paid with one stay, without it, as they do without the account.
     */
    @Transaction
    suspend fun deleteAllByAccountId(accountId: UUID) {
        unlinkPaymentSourcesOfAccount(accountId)
        deleteCreditCardRowsOfAccount(accountId)
    }

    @Query(
        "UPDATE payment_sources SET creditCardId = NULL " +
            "WHERE creditCardId IN (SELECT id FROM credit_cards WHERE accountId = :accountId)"
    )
    suspend fun unlinkPaymentSourcesOfAccount(accountId: UUID)

    @Query("DELETE FROM credit_cards WHERE accountId = :accountId")
    suspend fun deleteCreditCardRowsOfAccount(accountId: UUID)

    @Query("DELETE FROM credit_cards")
    suspend fun deleteAll()
}
