package com.nivy.transactions

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.AccountIncomeExpenseUseCase
import com.nivy.domain.usecase.account.AccountTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.insights.LentSample
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.ui.testing.firstChange
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.sameRow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.PeriodState
import com.nivy.wallet.ui.previewAccount
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.math.BigDecimal
import java.util.UUID

/**
 * An account's page comes in one piece as it opens, however long each of its parts takes to read: its
 * transactions never show before what goes over them, which would push them down. Back to it, it's there
 * as it was left. Measured on frames 20 ms apart, with the balance, the transactions, their days, what's
 * due and the next days read one after the other, two frames each.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PageOpeningTest {
    private val frames = mutableListOf<BufferedImage>()
    private var reads = List(Reads) { CompletableDeferred(Unit) }

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        // The mocks outlive the test, and hold it.
        frames.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `nothing shows until all of the page is there`() {
        // when
        open(PageSample.Bank)

        // then
        assertComesInOnePiece()
    }

    @Test
    fun `what a page left doesn't show on one just opened, another account's or the same`() {
        // given
        open(PageSample.Bank)

        listOf(Savings, PageSample.Bank).forEach { account ->
            // when
            frames.clear()
            open(account)

            // then
            assertComesInOnePiece()
        }
    }

    @Test
    fun `gone back to, the page is there from the first frame, and stays as it is`() {
        // given: another one opened from it, and one more from that
        open(PageSample.Bank)
        val left = frames.last()
        listOf(Savings, PageSample.Bank).forEach {
            frames.clear()
            open(it)
        }

        // when
        repeat(2) {
            frames.clear()
            nav.back()
            show(nav.currentScreen as TransactionsScreen)
        }

        // then
        val changed = frames.indexOfFirst { !it.same(left) }
        assertTrue("frame $changed isn't the page as it was left", changed < 0)
    }

    @Test
    fun `gone back to, the list is where it was left, though all of the page is read again`() {
        // given: the page at the top of its list
        open(PageSample.Bank)
        val top = frames.last()
        frames.clear()

        // when: left further down, then gone back to from another, and read once that one is gone
        val bank = TransactionsScreen(accountId = PageSample.Bank.id.value)
        reads = List(Reads) { CompletableDeferred() }
        var step by mutableIntStateOf(0)
        show {
            LaunchedEffect(Unit) {
                repeat(LastStep) {
                    repeat(FramesARead) { withFrameNanos {} }
                    step++
                }
                repeat(FramesARead) { withFrameNanos {} }
                reads.forEach { it.complete(Unit) }
            }
            if (step == 0) ListOf(bank, at = 2)
            if (step in 1..2) ListOf(TransactionsScreen(accountId = Savings.id.value), at = 0)
            if (step >= 2) Page(bank)
        }

        // then
        assertTrue("the page is back", frames.last().colors().size > 1)
        assertTrue("its list isn't at the top", !frames.last().same(top))
    }

    // The frames are blank, then the page as it stays.
    private fun assertComesInOnePiece() {
        val blank = frames.first()
        assertEquals("the first frame's colors", 1, blank.colors().size)
        val change = frames.firstChange(0 until blank.height)
        assertTrue("the page comes once the last part is read, in frame $change", change >= Reads * FramesARead)
        val moving = frames.drop(change).indexOfFirst { !it.same(frames.last()) }
        assertTrue("$moving frames after it comes, the page isn't as it stays", moving < 0)
    }

    private fun open(account: Account) {
        nav.navigateTo(TransactionsScreen(accountId = account.id.value))
        show(nav.currentScreen as TransactionsScreen)
    }

    // Shows [screen]'s page, which the view model reads a part at a time.
    private fun show(screen: TransactionsScreen) {
        reads = List(Reads) { CompletableDeferred() }
        show {
            LaunchedEffect(Unit) {
                reads.forEach { read ->
                    repeat(FramesARead) { withFrameNanos {} }
                    read.complete(Unit)
                }
            }
            Page(screen)
        }
    }

    private fun show(content: @Composable Pages.() -> Unit) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = PageSample.Today24) {
                NivyMaterial3Preview {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                        Pages { this@NivyPreview.TransactionsScreen(it) }.content()
                    }
                }
            }
        }
    }

    private fun interface Pages {
        @Composable
        fun Page(screen: TransactionsScreen)
    }

    // A list in the place of [screen]'s, left as that one would be: with its item [at] at the top.
    @Composable
    private fun ListOf(screen: TransactionsScreen, at: Int) {
        val list = rememberScrollPositionListState(key = "item_stats_lazy_column", screen = screen)
        LazyColumn(state = list) { items(10) { Spacer(Modifier.height(400.dp)) } }
        LaunchedEffect(Unit) { list.scrollToItem(at) }
    }

    private fun BufferedImage.same(other: BufferedImage) = (0 until height).all { y -> sameRow(other, y) }

    private fun BufferedImage.colors(): Set<Int> = getRGB(0, 0, width, height, null, 0, width).toSet()

    private val nav = Navigation()

    private val viewModel = TransactionsViewModel(
        accountRepository = mockk<AccountRepository> {
            coEvery { findById(PageSample.Bank.id) } returns PageSample.Bank
            coEvery { findById(Savings.id) } returns Savings
            coEvery { findAll() } returns listOf(PageSample.Bank, Savings)
        },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        periodState = PeriodState(PageSample.Today24),
        accountLogic = mockk<AccountTransactionsLogic> {
            coEvery { upcoming(any(), any()) } coAnswers { read(3, emptyList()) }
            coEvery { overdue(any(), any()) } returns emptyList()
            coEvery { total(any()) } returns 0.0
        },
        nextDaysLoader = mockk<NextDaysLoader> {
            coEvery { load(any(), any()) } coAnswers { read(4, LentSample.KeptAbove) }
        },
        categoryPeriodLoader = mockk(),
        accountInvestmentData = mockk(),
        accountCategoryDeletion = mockk(),
        categoryCreator = mockk(),
        accountCreator = mockk(),
        dueTransactionsUseCase = mockk(),
        appPreferences = mockk<AppPreferences> {
            coEvery { transfersAsIncomeExpense() } returns false
            coEvery { periodChartExpanded() } returns true
        },
        accountTransactionsUseCase = mockk<AccountTransactionsUseCase> {
            coEvery { transactions(any(), any()) } coAnswers { read(1, listOf(PageSample.Coffee)) }
        },
        transactionsWithDateDividersUseCase = mockk<TransactionsWithDateDividersUseCase> {
            coEvery { withDateDividers(any(), any()) } coAnswers { read(2, PageSample.State.history) }
        },
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
        },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } coAnswers {
                read(0, AccountBalanceDetails(firstArg(), BigDecimal("2419.50")))
            }
        },
        accountIncomeExpenseUseCase = AccountIncomeExpenseUseCase(
            accountTransactionsUseCase = mockk(),
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = mockk(),
        creditCardRepository = mockk<CreditCardRepository> { coEvery { findByAccount(any()) } returns emptyList() },
        accountValueRepository = mockk(),
        transactionRepository = mockk(),
        loanTransactionsUseCase = mockk(),
        deleteWithUndo = mockk(),
        timeProvider = PageSample.Today24,
        timeConverter = TestTimeConverter(),
        features = mockk(relaxed = true),
        userWrites = mockk(),
        dispatchers = TestDispatchersProvider,
        nav = nav,
    )

    // The activity's: it keeps the one view model from page to page.
    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore().also { store ->
            ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel as T
                },
            )[TransactionsViewModel::class.java]
        }
    }

    private suspend fun <T> read(part: Int, value: T): T {
        reads[part].await()
        return value
    }
}

private val Savings =
    previewAccount("Savings", color = Palette.Orange, icon = "bank", currency = "EUR", id = UUID(0, 11))

// 20 ms a frame.
private const val Fps = 50
private const val Duration = 400L

// The parts read one after the other, and the frames each takes.
private const val Reads = 5
private const val FramesARead = 2

// A page left, another opened, back to the first, which is behind the other at first, then alone.
private const val LastStep = 3
