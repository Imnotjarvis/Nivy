package com.nivy.data.backup.fake

import com.nivy.data.backup.BaseCurrencyOnRestore
import com.nivy.data.backup.NivyCompleteData
import org.jetbrains.annotations.VisibleForTesting

/** For a wallet with nothing in its base currency: the backup simply comes in. */
@VisibleForTesting
class FakeBaseCurrencyOnRestore : BaseCurrencyOnRestore {
    override suspend fun changeTo(backup: NivyCompleteData, restore: suspend (rate: Double) -> Unit): Boolean {
        restore(1.0)
        return true
    }
}
