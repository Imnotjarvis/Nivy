package com.nivy.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore

/**
 * The view models of the pages whose screen keeps them while another covers it ([Screen.keptWhileCovered]), in a
 * store for each page. A store is cleared once its page is left: it's no longer open, and off the screen, as one
 * going back is only once it has sunk away. This is a view model of the activity's: they go with the activity,
 * but not as Android recreates it, for a theme change say, nor while the app is locked and shows no page.
 */
internal class KeptPages : ViewModel() {
    private val stores = mutableMapOf<Page, ViewModelStore>()
    private val onScreen = mutableSetOf<Page>()

    /** The store of [page], the one it had if it was only covered. */
    fun storeOf(page: Page): ViewModelStore = stores.getOrPut(page) { ViewModelStore() }

    /** [page] is on the screen, or comes onto it. */
    fun comes(page: Page) {
        onScreen += page
    }

    /** [page] is off the screen: covered, or left, when it isn't among the [open] ones. */
    fun goes(page: Page, open: List<Page>) {
        onScreen -= page
        clearLeft(open)
    }

    /** Clears the stores of the pages that are left, neither [open] nor still on the screen. */
    fun clearLeft(open: List<Page>) {
        val left = stores.keys - onScreen - open.toSet()
        left.forEach { page -> stores.remove(page)?.clear() }
    }

    override fun onCleared() {
        stores.values.forEach(ViewModelStore::clear)
        stores.clear()
    }
}
