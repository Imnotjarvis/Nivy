package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.shown
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.NivyComponentPreview
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatLocal
import java.time.LocalDate

/**
 * A day's header, on the page above the day's panel: its date and weekday, and what the day came to
 * at the end, as the rows' amounts are, above zero in green with its "+", below it in the text's
 * color with its minus. A day with neither income nor expenses, only transfers or what's left out
 * of the statistics, shows no total. Days are 24 dp apart, the panel 12 dp under its header.
 */
@Composable
internal fun HistoryDateDivider(
    date: LocalDate,
    baseCurrency: String,
    income: Double,
    expenses: Double
) {
    Spacer(Modifier.height(24.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        val today = LocalTimeProvider.current.localDateNow()

        Column {
            Text(
                text = with(LocalTimeFormatter.current) {
                    date.atStartOfDay().format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = when (date) {
                    today -> {
                        stringResource(R.string.today)
                    }
                    today.minusDays(1) -> {
                        stringResource(R.string.yesterday)
                    }
                    today.plusDays(1) -> {
                        stringResource(R.string.tomorrow)
                    }
                    else -> {
                        date.formatLocal("EEEE")
                    }
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(Modifier.weight(1f))

        val cashflow = dayTotal(income = income, expenses = expenses)
        if (cashflow != null) {
            Text(
                text = (if (cashflow > 0) "+" else "") + amountAndCode(cashflow, baseCurrency),
                style = MaterialTheme.typography.numberBodyLarge.copy(
                    // Readable on light pages; the text color in minimal colors.
                    color = if (cashflow > 0) {
                        incomeGreen(MaterialTheme.colorScheme.background).shown()
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.Bold
                )
            )
        }

        // The rows' amounts end as far in: the panel's 16 dp and the row's own.
        Spacer(Modifier.width(32.dp))
    }

    Spacer(Modifier.height(12.dp))
}

/**
 * What a day came to, its [income] less its [expenses], or null for a day where nothing came in or
 * went out, only transfers or what's left out of the statistics, which shows no total. A day whose
 * income and expenses cancel out comes to 0, and shows it.
 */
internal fun dayTotal(income: Double, expenses: Double): Double? =
    if (income != 0.0 || expenses != 0.0) income - expenses else null

@Preview
@Composable
private fun Preview_Today() {
    NivyComponentPreview {
        HistoryDateDivider(
            date = LocalDate.now(),
            baseCurrency = "BGN",
            income = 13.50,
            expenses = 256.13
        )
    }
}

@Preview
@Composable
private fun Preview_Yesterday() {
    NivyComponentPreview {
        HistoryDateDivider(
            date = LocalDate.now().minusDays(1),
            baseCurrency = "BGN",
            income = 13.50,
            expenses = 256.13
        )
    }
}

@Preview
@Composable
private fun Preview_OneYear_Ago() {
    NivyComponentPreview {
        HistoryDateDivider(
            date = LocalDate.now().minusYears(1),
            baseCurrency = "BGN",
            income = 13.50,
            expenses = 256.13
        )
    }
}
