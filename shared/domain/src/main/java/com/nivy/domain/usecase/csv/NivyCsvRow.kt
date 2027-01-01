package com.nivy.domain.usecase.csv

/** A row of the CSV file Nivy exports. */
object NivyCsvRow {
    /** What leaves the account in a transfer: its Amount is 0.00, so that the column adds up without them. */
    const val TransferAmount = "Transfer Amount"

    val Columns = listOf(
        "Date",
        "Title",
        "Category",
        "Account",
        "Amount",
        "Currency",
        "Type",
        TransferAmount,
        "Transfer Currency",
        "To Account",
        "Receive Amount",
        "Receive Currency",
        "Description",
        "Due Date",
        "ID",
    )
}
