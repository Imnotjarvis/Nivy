package com.nivy.data.backup

/** A row of a CSV file that wasn't imported: its number in the file, what it holds and why it stayed out. */
data class RowNotImported(
    val index: Int,
    val content: List<String>,
    val problem: RowProblem,
)

/** Why a row of a CSV file wasn't imported: the first of these that holds, in the order it's read. */
enum class RowProblem {
    NoType,
    NoAmount,
    ZeroAmount,
    NoDate,
    NoAccount,

    /** A transfer whose other account the row doesn't name. */
    NoToAccount,
    SameAccount,

    /** A transfer between two currencies, without what arrived. */
    NoToAmount,

    /** Read in full, and still refused, as for an account that can't be made. */
    NotAdded,
}
