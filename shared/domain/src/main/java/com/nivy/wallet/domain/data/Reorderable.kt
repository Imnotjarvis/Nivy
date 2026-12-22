package com.nivy.wallet.domain.data

/** What the reorder dialog moves, and numbers by its place. */
interface Reorderable {
    fun withNewOrderNum(newOrderNum: Double): Reorderable
}
