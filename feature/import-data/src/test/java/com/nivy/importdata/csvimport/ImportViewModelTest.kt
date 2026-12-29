package com.nivy.importdata.csvimport

import android.content.Context
import android.net.Uri
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.ImportResult
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.RootScreen
import com.nivy.importdata.cashew.LeftOut
import com.nivy.importdata.usecase.CashewImportResult
import com.nivy.importdata.usecase.ImportCashewUseCase
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.Navigation
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest {
    private val backup = mockk<Uri>()
    private val restored = ImportResult(
        rowsFound = 10,
        transactionsImported = 10,
        accountsImported = 2,
        categoriesImported = 3,
        failedRows = persistentListOf(),
    )
    private val backupDataUseCase = mockk<BackupDataUseCase> {
        coEvery { importBackupFile(backup, any()) } returns restored
    }
    private val nav = mockk<Navigation>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val onboarding = mockk<OnboardingViewModel>(relaxed = true)

    // The screen that picks the file: it hands the view model the backup at once.
    private val screen = mockk<Context>(moreInterfaces = arrayOf(RootScreen::class)) {
        every { (this@mockk as RootScreen).openFile(any()) } answers { firstArg<(Uri) -> Unit>()(backup) }
    }

    private val fromCashew = CashewImportResult(
        result = restored.copy(rowsFound = 120, transactionsImported = 118),
        plannedPayments = 4,
        leftOut = listOf(LeftOut(LeftOut.Reason.NoAmount, listOf(LeftOut.Item("Free coffee")))),
    )
    private val importCashew = mockk<ImportCashewUseCase> {
        coEvery { import(backup, any()) } returns fromCashew
    }

    private val viewModel = ImportViewModel(
        nav = nav,
        backupDataUseCase = backupDataUseCase,
        importCashew = importCashew,
        dispatchers = TestDispatchersProvider,
        toaster = toaster,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a picked backup is restored, and its result shown`() {
        viewModel.uploadFile(screen)

        viewModel.importStep shouldBe ImportStep.RESULT
        viewModel.importResult shouldBe restored
        coVerify { toaster wasNot Called }
    }

    @Test
    fun `an import with no rate for the wallet's own amounts says so beside its result`() {
        // given
        val eurosToDollars = MissingRate(from = AssetCode.EUR, to = AssetCode.USD)
        coEvery { backupDataUseCase.importBackupFile(backup, any()) } returns
            restored.copy(missingRate = eurosToDollars)
        coEvery { importCashew.import(backup, any()) } returns
            fromCashew.copy(result = restored.copy(missingRate = eurosToDollars))

        // when
        viewModel.uploadFile(screen)

        // then
        viewModel.importStep shouldBe ImportStep.RESULT
        coVerify(exactly = 1) { toaster.show(R.string.msg_earlier_amounts_not_converted, "EUR", "USD") }

        // when
        viewModel.chooseCashew()
        viewModel.uploadFile(screen)

        // then
        coVerify(exactly = 2) { toaster.show(R.string.msg_earlier_amounts_not_converted, "EUR", "USD") }
    }

    @Test
    fun `finishing a restore started from onboarding tells it the wallet came in, and leaves the screen`() {
        viewModel.uploadFile(screen)

        viewModel.finish(ImportScreen(launchedFromOnboarding = true), onboarding)

        verify(exactly = 1) { onboarding.importFinished(success = true) }
        verify(exactly = 1) { nav.back() }
        viewModel.importStep shouldBe ImportStep.IMPORT_FROM
    }

    @Test
    fun `a restore that brought in less than half the rows isn't a success for onboarding`() {
        // 1 of 10 rows: the result page says it failed
        coEvery { backupDataUseCase.importBackupFile(backup, any()) } returns restored.copy(transactionsImported = 1)
        viewModel.uploadFile(screen)

        viewModel.finish(ImportScreen(launchedFromOnboarding = true), onboarding)

        verify(exactly = 1) { onboarding.importFinished(success = false) }
    }

    @Test
    fun `finishing a restore started from the settings leaves the screen, and tells onboarding nothing`() {
        viewModel.uploadFile(screen)

        viewModel.finish(ImportScreen(launchedFromOnboarding = false), onboarding)

        verify(exactly = 0) { onboarding.importFinished(any()) }
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `choosing Cashew shows its steps, and the file picked is imported as Cashew's`() {
        // when
        viewModel.chooseCashew()

        // then
        viewModel.source shouldBe ImportSource.CASHEW
        viewModel.importStep shouldBe ImportStep.INSTRUCTIONS

        // when
        viewModel.uploadFile(screen)

        // then
        viewModel.importStep shouldBe ImportStep.RESULT
        viewModel.importResult shouldBe fromCashew.result
        viewModel.cashewResult shouldBe fromCashew
        coVerify(exactly = 0) { backupDataUseCase.importBackupFile(any(), any()) }
    }

    @Test
    fun `back from Cashew's steps returns to the choice, and a backup then restores as one`() {
        // given
        viewModel.chooseCashew()

        // when
        viewModel.onBack()
        viewModel.chooseNivyBackup()
        viewModel.uploadFile(screen)

        // then
        viewModel.importResult shouldBe restored
        viewModel.cashewResult shouldBe null
        coVerify(exactly = 0) { importCashew.import(any(), any()) }
    }

    @Test
    fun `a Cashew import from onboarding that brought the wallet in finishes it`() {
        // given
        viewModel.chooseCashew()
        viewModel.uploadFile(screen)

        // when
        viewModel.finish(ImportScreen(launchedFromOnboarding = true), onboarding)

        // then
        verify(exactly = 1) { onboarding.importFinished(success = true) }
    }

    @Test
    fun `the same Cashew file again from onboarding finishes it too, though nothing's new in it`() {
        // given
        coEvery { importCashew.import(backup, any()) } returnsMany listOf(
            fromCashew,
            CashewImportResult(
                result = restored.copy(rowsFound = 120, transactionsImported = 0),
                leftOut = listOf(LeftOut(LeftOut.Reason.InNivyAlready, listOf(LeftOut.Item("Coffee")))),
            ),
        )
        viewModel.chooseCashew()
        viewModel.uploadFile(screen)

        // when: back from the result, the file is picked again
        viewModel.onBack()
        viewModel.chooseCashew()
        viewModel.uploadFile(screen)
        viewModel.finish(ImportScreen(launchedFromOnboarding = true), onboarding)

        // then
        verify(exactly = 1) { onboarding.importFinished(success = true) }
    }

    @Test
    fun `an import starts from zero percent, wherever the one before it got to`() {
        // given
        coEvery { backupDataUseCase.importBackupFile(backup, any()) } coAnswers {
            secondArg<suspend (Double) -> Unit>()(1.0)
            restored
        }
        viewModel.uploadFile(screen)
        val before = viewModel.importProgressPercent

        // when
        var atStart: Int? = null
        coEvery { backupDataUseCase.importBackupFile(backup, any()) } answers {
            atStart = viewModel.importProgressPercent
            restored
        }
        viewModel.uploadFile(screen)

        // then
        before shouldBe 100
        atStart shouldBe 0
    }

    @Test
    fun `skipping from onboarding moves it on without a restore`() {
        viewModel.skip(ImportScreen(launchedFromOnboarding = true), onboarding)

        verify(exactly = 1) { onboarding.importSkip() }
        verify(exactly = 0) { onboarding.importFinished(any()) }
        verify(exactly = 1) { nav.back() }
    }
}
