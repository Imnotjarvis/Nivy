package com.nivy.transactions

import com.nivy.base.model.AccountType
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What an account's dialog, opened with a balance of 100, saves of the balance it closes with. */
class BalanceToSaveTest {
    private val bank = previewAccount("Bank", color = Palette.Blue)
    private val dialog = AccountModalData(account = bank, baseCurrency = "EUR", balance = 100.0)

    @Test
    fun `a balance typed is saved`() {
        dialog.balanceToSave(edited = bank, balance = 80.0) shouldBe 80.0
    }

    @Test
    fun `one left as it was isn't, whatever else changed`() {
        dialog.balanceToSave(edited = bank.copy(includeInBalance = false), balance = 100.0) shouldBe null
    }

    @Test
    fun `an account made another type keeps the balance shown`() {
        dialog.balanceToSave(edited = bank.copy(type = AccountType.INVESTMENT), balance = 100.0) shouldBe 100.0
    }
}
