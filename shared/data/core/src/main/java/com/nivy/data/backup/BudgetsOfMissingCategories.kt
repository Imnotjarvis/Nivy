package com.nivy.data.backup

import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.model.Budget
import com.nivy.data.model.CategoryId
import com.nivy.data.model.without
import com.nivy.data.repository.mapper.BudgetMapper

/**
 * These budgets of a backup without the categories that aren't among [categories], as when a category is
 * deleted: each counts the others it has, and one that counted no other stays out, as it would show nothing
 * spent for good.
 */
internal fun List<BudgetEntity>.withoutMissing(categories: Set<CategoryId>): List<BudgetEntity> =
    with(BudgetMapper()) {
        mapNotNull { entity ->
            val budget = entity.toDomain().getOrNull()
            val missing = budget?.categories.orEmpty() - categories
            if (missing.isEmpty()) {
                entity
            } else {
                missing.fold(budget) { left: Budget?, id -> left?.without(category = id) }?.toEntity()
            }
        }
    }
