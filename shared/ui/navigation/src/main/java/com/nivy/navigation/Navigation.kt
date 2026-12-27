package com.nivy.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

// The app's screen back stack. Dialogs, and screens that handle Back themselves, get it first; what
// none of them takes goes back a screen (AnimatedScreens). With none to go back to, nothing in the
// app takes Back, and Android leaves it.
@Stable
@Singleton
class Navigation @Inject constructor() {
  var currentScreen: Screen? by mutableStateOf(null)
    private set

  private val backStack = mutableStateListOf<Screen>()
  var lastScreen: Screen? = null
    private set

  /** The page that's shown. */
  internal val page: Page get() = Page(currentScreen, depth = backStack.size)

  /** Every page that's open: those covered, the first opened first, then the one that's shown. */
  internal val openPages: List<Page>
    get() = backStack.mapIndexed { depth, screen -> Page(screen, depth) } + page

  /** How many of the shown page's own steps Back would undo first (PageStepBackHandler). */
  internal var pageSteps by mutableIntStateOf(0)

  /** The page Back uncovers, when it can be shown behind this one: null when there's none, or it can't. */
  internal val pageBehind: Page?
    get() {
      if (pageSteps > 0) return null
      val screen = backStack.lastOrNull() ?: return null
      return Page(screen, depth = backStack.lastIndex).takeIf { animates(from = currentScreen, to = screen) }
    }

  /** The page that's drawn back from the top of the screen, while it is, off the one behind it. */
  internal var drawnBack: Page? by mutableStateOf(null)

  /** Whether the status bar is over [page]: the one shown or, while that one's drawn back, the one behind. */
  internal fun hasStatusBar(page: Page): Boolean {
    val shown = this.page
    return page == if (drawnBack == shown) pageBehind ?: shown else shown
  }

  /** How the latest screen change animates; null when it doesn't. */
  internal var animation: ScreenAnimation? by mutableStateOf(null)
    private set

  fun navigateTo(screen: Screen) {
    animation = ScreenAnimation.Opening.takeIf { animates(from = lastScreen, to = screen) }
    lastScreen?.let(backStack::add)
    switchScreen(screen)
  }

  fun backStackEmpty() = backStack.isEmpty()

  /** Whether [screen] is shown, or covered by what was opened from it: going back leads to it. */
  fun isOpen(screen: Screen) = screen == currentScreen || screen in backStack

  fun back(): Boolean {
    if (!backStackEmpty()) {
      val screen = backStack.removeAt(backStack.lastIndex)
      animation = ScreenAnimation.Closing.takeIf { animates(from = lastScreen, to = screen) }
      switchScreen(screen)
      return true
    }
    return false
  }

  /** Goes back or, with nothing to go back to, as in an editor a widget opened, to the main page. */
  fun backOrMain() {
    if (back()) return
    resetBackStack()
    navigateTo(MainScreen)
  }

  /**
   * Goes back from [screen], which has nothing to show any more. Behind another, while Back is held on
   * that one, it isn't the one to leave yet: it goes once it's shown, and not if Back is carried back.
   */
  suspend fun backFrom(screen: Screen) {
    snapshotFlow { currentScreen }.first { it == screen }
    back()
  }

  private fun switchScreen(screen: Screen) {
    this.currentScreen = screen
    lastScreen = screen
  }

  fun resetBackStack() {
    backStack.clear()
    lastScreen = null
  }
}

// The first screen just shows. A screen of the same kind would share its view model with the one
// it covers, both on screen while it animates.
private fun animates(from: Screen?, to: Screen) = from != null && from::class != to::class

/**
 * A [screen] in its place: [depth] is how many it covers, which tells it from the same screen opened
 * again further on.
 */
internal data class Page(val screen: Screen?, val depth: Int)

/** A screen rising over the one it covers, or sinking off the one it uncovers. */
internal enum class ScreenAnimation { Opening, Closing }
