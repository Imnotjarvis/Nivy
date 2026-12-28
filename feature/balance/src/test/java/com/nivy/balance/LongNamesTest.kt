package com.nivy.balance

import com.nivy.balance.detail.Holding
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotContainAnyOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** The Balance page with names as long as people give, on a narrow phone and in larger text: none is cut. */
class LongNamesTest : LaidOutTest() {
    @Test
    fun `every name and every note is whole`() {
        // given
        val detail = checkNotNull(BalanceSample.State.detail)
        val account = NotBlankTrimmedString.unsafe("Savings for the new house")
        val insurance = "Home and car insurance"
        fun List<Holding>.renamed() = map { it.copy(account = it.account.copy(name = account)) }.toImmutableList()
        val state = BalanceSample.State.copy(
            detail = detail.copy(
                holdings = detail.holdings.copy(
                    assets = detail.holdings.assets.renamed(),
                    debts = detail.holdings.debts.renamed(),
                ),
                comingUp = detail.comingUp
                    .map { it.copy(title = insurance, account = it.account?.copy(name = account)) }
                    .toImmutableList(),
            )
        )

        // when
        page(state)

        // then
        cut().shouldBeEmpty()

        // when
        page(state, textSize = 1.3f)

        // then
        cut() shouldNotContainAnyOf listOf(account.value, insurance)
    }

    private fun page(state: BalanceState, textSize: Float = 1f) = draw(width = 360, textSize) {
        NivyPreview(timeProvider = BalanceSample.November9) { UI(state = state) }
    }
}
