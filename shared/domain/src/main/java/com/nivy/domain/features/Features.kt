package com.nivy.domain.features

interface Features {
    val compactAccountsMode: BoolFeature
    val compactCategoriesMode: BoolFeature
    val showTitleSuggestions: BoolFeature
    val showCategorySearchBar: BoolFeature
    val hideTotalBalance: BoolFeature
    val leftADayOnHome: BoolFeature
    val standardKeypadLayout: BoolFeature
    val showAccountColorsInTransactions: BoolFeature
    val compactTransactionsMode: BoolFeature

    val allFeatures: List<BoolFeature>
}
