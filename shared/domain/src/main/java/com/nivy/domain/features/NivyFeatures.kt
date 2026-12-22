package com.nivy.domain.features

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NivyFeatures @Inject constructor() : Features {

    override val compactAccountsMode = BoolFeature(
        key = "compact_account_ui",
        defaultValue = false
    )

    override val compactCategoriesMode = BoolFeature(
        key = "compact_category_ui",
        defaultValue = false
    )

    override val showTitleSuggestions = BoolFeature(
        key = "show_title_suggestions",
        defaultValue = true
    )

    override val showCategorySearchBar = BoolFeature(
        key = "search_categories",
        defaultValue = true
    )

    override val hideTotalBalance = BoolFeature(
        key = "hide_total_balance",
        defaultValue = false
    )

    override val leftADayOnHome = BoolFeature(
        key = "left_a_day_on_home",
        defaultValue = true
    )

    override val standardKeypadLayout = BoolFeature(
        key = "enable_standard_keypad_layout",
        defaultValue = false
    )

    override val showAccountColorsInTransactions = BoolFeature(
        key = "show_account_color",
        defaultValue = false
    )

    override val compactTransactionsMode = BoolFeature(
        key = "compact_transaction_ui",
        defaultValue = false
    )

    override val allFeatures: List<BoolFeature>
        get() = listOf(
            compactAccountsMode,
            compactCategoriesMode,
            showTitleSuggestions,
            showCategorySearchBar,
            hideTotalBalance,
            leftADayOnHome,
            standardKeypadLayout,
            showAccountColorsInTransactions,
            compactTransactionsMode
        )
}
