package de.andreasnoebel.stickerlink.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import de.andreasnoebel.stickerlink.ui.components.ContainerScreen
import de.andreasnoebel.stickerlink.ui.components.LocalSharedTransitionScope

/** Shows the last screen of [backStack]. Each screen keeps its state until it is removed. */
@Composable
fun ScreenDisplay(
    backStack: NavBackStack<NavKey>,
    screens: EntryProviderScope<NavKey>.() -> Unit
) {
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            Screens(backStack, screens)
        }
    }
}

/** For screens that fade in and out instead of sliding */
val fadingScreen: Map<String, Any> =
    NavDisplay.transitionSpec { Transitions.fadeEnter togetherWith Transitions.fadeExit } +
            NavDisplay.popTransitionSpec {
                Transitions.fadeEnter togetherWith Transitions.fadeExit
            } +
            NavDisplay.predictivePopTransitionSpec {
                Transitions.fadeEnter togetherWith Transitions.fadeExit
            }

/** For screens inside of a [ContainerScreen], which moves and fades on its own */
val growingScreen: Map<String, Any> =
    NavDisplay.transitionSpec { EnterTransition.None togetherWith Transitions.dim } +
            NavDisplay.popTransitionSpec {
                Transitions.brighten togetherWith ExitTransition.KeepUntilTransitionsFinished
            } +
            NavDisplay.predictivePopTransitionSpec {
                Transitions.brighten togetherWith ExitTransition.KeepUntilTransitionsFinished
            }

@Composable
private fun Screens(
    backStack: NavBackStack<NavKey>,
    screens: EntryProviderScope<NavKey>.() -> Unit
) {
    NavDisplay(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        transitionSpec = { Transitions.enter togetherWith Transitions.exit },
        popTransitionSpec = { Transitions.popEnter togetherWith Transitions.popExit },
        predictivePopTransitionSpec = {
            Transitions.gestureEnter(it) togetherWith Transitions.gestureExit(it)
        },
        entryProvider = entryProvider(builder = screens)
    )
}

// A screen can still be tapped while it disappears. That must not open or close another one, so
// every change names the screen it comes from.

fun NavBackStack<NavKey>.open(from: NavKey, screen: NavKey) {
    if (last() == from) add(screen)
}

/** @param onLast called instead of closing the only screen */
fun NavBackStack<NavKey>.close(screen: NavKey, onLast: () -> Unit = {}) {
    if (last() != screen) return
    if (size == 1) onLast() else removeAt(lastIndex)
}

/** Opens [screen] instead of [from]. */
fun NavBackStack<NavKey>.replace(from: NavKey, screen: NavKey) {
    if (last() == from) set(lastIndex, screen)
}

/** Opens [screen] and removes everything before it. */
fun NavBackStack<NavKey>.restartWith(from: NavKey, screen: NavKey) {
    if (last() != from) return
    clear()
    add(screen)
}
