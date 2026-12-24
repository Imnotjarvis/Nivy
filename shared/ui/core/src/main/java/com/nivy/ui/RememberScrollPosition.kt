package com.nivy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Static field, contains all scroll values
 */
private val saveMap = mutableMapOf<String, KeyParams>()

// How far down each page that another covers was, by its key.
private val coveredPages = mutableMapOf<String, Int>()

// The same of those that are lists: the first row in sight, and how far down it.
private val coveredLists = mutableMapOf<String, Pair<Int, Int>>()

@Immutable
private data class KeyParams(
    val params: String,
    val index: Int,
    val scrollOffset: Int
)

/**
 * Save scroll state on all time.
 * @param key value for comparing screen
 * @param params arguments for find different between equals screen
 */
@Composable
fun rememberScrollPositionListState(key: String, params: String = ""): LazyListState {
    val scrollState = rememberSaveable(saver = LazyListState.Saver) {
        val saved = saveMap[key]?.takeIf { it.params == params }
        LazyListState(saved?.index ?: 0, saved?.scrollOffset ?: 0)
    }
    DisposableEffect(Unit) {
        onDispose {
            val lastIndex = scrollState.firstVisibleItemIndex
            val lastOffset = scrollState.firstVisibleItemScrollOffset
            saveMap[key] = KeyParams(params, lastIndex, lastOffset)
        }
    }
    return scrollState
}

/**
 * How far a page that isn't a list is scrolled. A page [covered] by one opened from it, as it says
 * when it stops showing, comes back to where it was left; left for good, it starts at its top.
 * @param key value for comparing screen
 */
@Composable
fun rememberPageScrollState(key: String, covered: () -> Boolean): ScrollState {
    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(coveredPages[key] ?: 0) }
    val stillThere by rememberUpdatedState(covered)
    DisposableEffect(key) {
        onDispose { if (stillThere()) coveredPages[key] = scrollState.value else coveredPages.remove(key) }
    }
    return scrollState
}

/** [rememberPageScrollState] of a page that's a list, for a screen that's the same object each time it opens. */
@Composable
fun rememberPageListState(key: String, covered: () -> Boolean): LazyListState {
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        val (index, offset) = coveredLists[key] ?: (0 to 0)
        LazyListState(index, offset)
    }
    val stillThere by rememberUpdatedState(covered)
    DisposableEffect(key) {
        onDispose {
            if (stillThere()) {
                coveredLists[key] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            } else {
                coveredLists.remove(key)
            }
        }
    }
    return listState
}

/**
 * The scroll position of this opening of [screen], the screen as the back stack holds it. Opened
 * anew, the same screen or another, the list starts at its top; uncovered, by going back to it,
 * it's this same screen again, and the list returns to where it was left.
 * @param key value for comparing screen
 */
@Composable
fun rememberScrollPositionListState(key: String, screen: Any): LazyListState =
    rememberScrollPositionListState(key = key, params = System.identityHashCode(screen).toString())
