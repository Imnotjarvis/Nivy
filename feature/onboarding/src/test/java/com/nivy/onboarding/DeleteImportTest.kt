package com.nivy.onboarding

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.design.utils.hideKeyboard
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestBack
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What Back asks from the first start's currency, before it deletes a wallet just imported. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteImportTest : PageTapTest() {
    private val deleteAllData = mockk<DeleteAllDataUseCase>(relaxed = true)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) { coEvery { settings() } returns null }
    private val viewModel by lazy {
        OnboardingViewModel(
            nav = mockk(relaxed = true),
            appPreferences = appPreferences,
            accountBalanceUseCase = mockk(),
            categoryCreator = mockk(),
            categoryRepository = mockk<CategoryRepository>(),
            accountCreator = mockk(),
            accountRepository = mockk<AccountRepository>(),
            baseCurrencyAmountsUseCase = mockk<BaseCurrencyAmountsUseCase>(),
            transactionReminderScheduler = mockk(),
            starterData = mockk(),
            deleteAllDataUseCase = deleteAllData,
            dispatchers = TestDispatchersProvider,
            toaster = mockk(),
            userWrites = UserWrites(mockk(), SaveHaptics()),
        )
    }

    // The page's view model is its activity's: this one hands it the test's.
    private val activity = object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory: ViewModelProvider.Factory =
            viewModelFactory { initializer { viewModel } }
    }
    private val back = TestBack()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkStatic(Keyboard)
        viewModel.importFinished(success = true)
    }

    @After
    fun tearDown() {
        unmockkStatic(Keyboard)
        Dispatchers.resetMain()
    }

    @Test
    fun `it says what going back deletes, and deletes it only then`() {
        // when
        onTheCurrency(
            tapNamed("Back"),
            {
                words shouldContainAll listOf(
                    Question,
                    "Going back deletes everything you've added so far, but not the file.",
                )
                coVerify(exactly = 0) { deleteAllData() }
                tap("Delete")()
            },
        )

        // then
        coVerify(exactly = 1) { deleteAllData() }
        words shouldNotContain Question
        words shouldNotContain Currency
    }

    @Test
    fun `closed in any way, it deletes nothing, and the currency is still to be chosen`() {
        listOf(closeSheet(), tapOutside(), back::letGo).forEach { close ->
            // when: asked by Android's Back
            onTheCurrency(back::letGo, { words shouldContain Question }, close)

            // then
            words shouldNotContain Question
            words shouldContain Currency
        }
        coVerify(exactly = 0) { deleteAllData() }
    }

    @Test
    fun `back again while it's deleted asks nothing more, nor when starting fresh after it`() {
        // given
        val deleted = CompletableDeferred<Unit>()
        coEvery { deleteAllData() } coAnswers { deleted.await() }

        // when
        onTheCurrency(
            back::letGo,
            tap("Delete"),
            back::letGo,
            {
                words shouldContain Currency
                words shouldNotContain Question
                deleted.complete(Unit)
            },
            tap("Get started"),
            tap("Start fresh"),
        )

        // then
        words shouldContain Currency
        words shouldNotContain Question
        coVerify(exactly = 1) { deleteAllData() }
    }

    @Test
    fun `the keyboard is put away before it asks`() {
        // when
        onTheCurrency({ verify(exactly = 0) { hideKeyboard(any()) } }, tapNamed("Back"))

        // then
        verify(exactly = 1) { hideKeyboard(any()) }
        words shouldContain Question
    }

    private fun onTheCurrency(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            val box = this
            CompositionLocalProvider(
                LocalViewModelStoreOwner provides activity,
                LocalOnBackPressedDispatcherOwner provides back,
            ) { box.OnboardingScreen() }
        }
    }

    private companion object {
        const val Question = "Delete what you imported?"
        const val Currency = "Set currency"

        // The file of hideKeyboard.
        const val Keyboard = "com.nivy.design.utils.KeyboardKt"
    }
}
