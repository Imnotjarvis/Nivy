package com.nivy.wallet.utils

import io.kotest.matchers.shouldBe
import org.junit.Test

class KeptOnOneLineTest {
    @Test
    fun `an amount stays on a line with its code`() {
        keptAmount(5_016.6, "EUR") shouldBe "5,016.60\u00A0EUR"
        "Rising steadily, about 21 EUR more each month".amountsUnbroken("EUR") shouldBe
            "Rising steadily, about 21\u00A0EUR more each month"
        "+562.75 EUR in 3 months, +30%".amountsUnbroken("EUR") shouldBe "+562.75\u00A0EUR in 3 months, +30%"
    }

    @Test
    fun `a name or a date stays on a line whole`() {
        "Nov 6, 2026".unbroken() shouldBe "Nov\u00A06,\u00A02026"
    }
}
