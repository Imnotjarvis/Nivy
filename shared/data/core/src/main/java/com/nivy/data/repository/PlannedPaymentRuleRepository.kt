package com.nivy.data.repository

import com.nivy.data.db.dao.PlannedPaymentRuleDao
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import javax.inject.Inject

/** Rules that aren't valid are left out. */
class PlannedPaymentRuleRepository @Inject constructor(
    private val plannedPaymentRuleDao: PlannedPaymentRuleDao,
    private val mapper: PlannedPaymentRuleMapper,
) {

    suspend fun findAllByOneTime(oneTime: Boolean): List<PlannedPaymentRule> =
        plannedPaymentRuleDao.findAllByOneTime(oneTime).mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    /** The rules added on their own when they come due. */
    suspend fun findAllAutomatic(): List<PlannedPaymentRule> =
        plannedPaymentRuleDao.findAllAutomatic().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findById(id: PlannedPaymentRuleId): PlannedPaymentRule? =
        plannedPaymentRuleDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun count(): Long = plannedPaymentRuleDao.countPlannedPayments()

    suspend fun save(value: PlannedPaymentRule): Unit = plannedPaymentRuleDao.save(with(mapper) { value.toEntity() })

    suspend fun deleteById(id: PlannedPaymentRuleId): Unit = plannedPaymentRuleDao.deleteById(id.value)

    suspend fun deleteAllByAccountId(accountId: AccountId): Unit =
        plannedPaymentRuleDao.deleteAllByAccountId(accountId.value)

    suspend fun deleteAll(): Unit = plannedPaymentRuleDao.deleteAll()
}
