package com.nivy.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import org.junit.Test

/** The view models of pages that keep them while covered, and when they're cleared. */
class KeptPagesTest {
    private val activity = ViewModelStore()
    private val kept = ViewModelProvider.create(activity, viewModelFactory { initializer { KeptPages() } })[
        KeptPages::class,
    ]

    @Test
    fun `a page that's covered has the same view model as it's back`() {
        // given
        val model = open(Insights)

        // when
        kept.goes(Insights, open = listOf(Home, Insights, Over))

        // then
        model.cleared shouldBe false
        open(Insights) shouldBeSameInstanceAs model
    }

    @Test
    fun `a page going back keeps its view model until it's off the screen`() {
        // given
        val model = open(Insights)

        // when: Back, and it's still sinking
        kept.clearLeft(open = listOf(Home))

        // then
        model.cleared shouldBe false

        // when
        kept.goes(Insights, open = listOf(Home))

        // then
        model.cleared shouldBe true
        open(Insights) shouldNotBeSameInstanceAs model
    }

    @Test
    fun `a page left while another covers it is cleared at once`() {
        // given
        val model = open(Insights)
        kept.goes(Insights, open = listOf(Home, Insights, Over))

        // when: straight home
        kept.clearLeft(open = listOf(Home))

        // then
        model.cleared shouldBe true
    }

    @Test
    fun `the same screen open twice has a view model in each place, each cleared by itself`() {
        // given
        val again = Insights.copy(depth = 3)
        val first = open(Insights)
        kept.goes(Insights, open = listOf(Home, Insights, Over))
        val second = open(again)
        second shouldNotBeSameInstanceAs first

        // when
        kept.goes(again, open = listOf(Home, Insights, Over))

        // then
        second.cleared shouldBe true
        first.cleared shouldBe false
    }

    @Test
    fun `all of them go with the activity`() {
        // given
        val shown = open(Insights)
        val covered = open(Over)
        kept.goes(Over, open = listOf(Home, Over, Insights))

        // when
        activity.clear()

        // then
        shown.cleared shouldBe true
        covered.cleared shouldBe true
    }

    // [page] comes onto the screen, and asks for its view model.
    private fun open(page: Page): Model {
        kept.comes(page)
        return ViewModelProvider.create(kept.storeOf(page), viewModelFactory { initializer { Model() } })[Model::class]
    }

    private class Model : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    private companion object {
        val Home = Page(MainScreen, depth = 0)
        val Insights = Page(InsightsScreen, depth = 1)
        val Over = Page(PaymentAppsScreen, depth = 2)
    }
}
