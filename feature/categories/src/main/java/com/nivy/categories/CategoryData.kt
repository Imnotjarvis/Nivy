package com.nivy.categories

import com.nivy.data.model.Category

data class CategoryData(
    val category: Category,
    val monthlyBalance: Double,
    val monthlyExpenses: Double,
    val monthlyIncome: Double
)
