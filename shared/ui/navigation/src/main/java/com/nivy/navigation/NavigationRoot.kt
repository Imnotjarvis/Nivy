package com.nivy.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

private val LocalNavigation = compositionLocalOf<Navigation> { error("No LocalNavigation") }

/**
 * The pages of [navigation], each drawn by [navGraph]. What a page saves, as how far it's scrolled, is kept in
 * [saved] for as long as the page is open: hold it above what takes the pages off the screen, as the lock does.
 */
@Composable
fun NavigationRoot(
    navigation: Navigation,
    saved: SaveableStateHolder = rememberSaveableStateHolder(),
    navGraph: @Composable (screen: Screen?) -> Unit
) {
    val kept = LocalViewModelStoreOwner.current?.let { activity -> viewModel(activity) { KeptPages() } }
    // A page left while another covers it, as going home does, isn't composed to say so itself. Nor is one that
    // was open as Android closed the app: what it saved is there again, but not the page.
    LaunchedEffect(navigation, kept, saved) {
        snapshotFlow { navigation.openPages }.collect { open ->
            kept?.clearLeft(open)
            (saved.keys - open.map(Page::hashCode).toSet()).forEach(saved::removeState)
        }
    }
    CompositionLocalProvider(
        LocalNavigation provides navigation,
    ) {
        AnimatedScreens(navigation) { page ->
            val screen = page.screen
            // By its hash: Android can't save a page itself.
            saved.SaveableStateProvider(page.hashCode()) {
                when {
                    // Legacy screens keep their view models in the activity's store, for its lifetime.
                    screen == null || screen.isLegacy -> navGraph(screen)
                    screen.keptWhileCovered -> KeptScope(page, navigation, kept) { navGraph(screen) }
                    else -> ScreenScope(screen) { navGraph(screen) }
                }
            }
        }
    }
}

/**
 * A ViewModelStore of the screen's own, cleared when it's left or covered: [screenScopedViewModel]
 * reads it through [LocalViewModelStoreOwner]. The activity's store, where RootActivity's and the
 * legacy screens' view models live, is never touched.
 */
@Composable
private fun ScreenScope(screen: Screen, content: @Composable () -> Unit) {
    val activity = requireNotNull(LocalViewModelStoreOwner.current) { NoOwner }
    val owner = remember(screen) { ScreenViewModelStoreOwner(activity, ViewModelStore()) }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        content()
    }
}

/**
 * As [ScreenScope], for a screen whose view models live on while another covers it
 * ([Screen.keptWhileCovered]): the store is the [page]'s among those [kept], which clears it once the page
 * is left.
 */
@Composable
private fun KeptScope(page: Page, navigation: Navigation, kept: KeptPages?, content: @Composable () -> Unit) {
    val activity = requireNotNull(LocalViewModelStoreOwner.current) { NoOwner }
    val pages = requireNotNull(kept) { NoOwner }
    val owner = remember(page, pages) { ScreenViewModelStoreOwner(activity, pages.storeOf(page)) }
    DisposableEffect(page, pages) {
        pages.comes(page)
        onDispose { pages.goes(page, navigation.openPages) }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        content()
    }
}

private const val NoOwner = "No ViewModelStoreOwner provided"

private class ScreenViewModelStoreOwner(
    private val activity: ViewModelStoreOwner,
    override val viewModelStore: ViewModelStore,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    // The activity's factory (Hilt's) and saved state build the screen's view models.
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = (activity as HasDefaultViewModelProviderFactory).defaultViewModelProviderFactory

    override val defaultViewModelCreationExtras: CreationExtras
        get() = (activity as HasDefaultViewModelProviderFactory).defaultViewModelCreationExtras
}

@Composable
@ReadOnlyComposable
fun navigation(): Navigation {
    return LocalNavigation.current
}

/**
 * Provides a [ViewModel] instance scoped to the screen's life: when the user leaves the screen,
 * its view models are destroyed, and so they are when another screen covers it, unless it's one that
 * [keeps them][Screen.keptWhileCovered]. Legacy screens have no scope of their own, so there it is the
 * activity's view model.
 */
@Composable
inline fun <reified T : ViewModel> screenScopedViewModel(): T {
    val viewModelStoreOwner = LocalViewModelStoreOwner.current
    requireNotNull(viewModelStoreOwner) { "No ViewModelStoreOwner provided" }
    val viewModelProvider = remember(viewModelStoreOwner) { ViewModelProvider(viewModelStoreOwner) }
    return viewModelProvider[T::class.java]
}

/**
 * Goes back as the system back button does: open dialogs and the current screen's BackHandlers
 * get it first, then the back stack. For in-app back buttons.
 */
@Composable
fun rememberOnBack(): () -> Unit {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    return remember(dispatcher) { { dispatcher?.onBackPressed() } }
}
