package de.andreasnoebel.stickerlink.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigationevent.NavigationEvent

/**
 * Screens lie on top of each other: a new one slides in from the right and leaves the same way. The
 * one below moves only a little and is dimmed.
 */
object Transitions {
    private const val DURATION = 350
    private const val DIMMED = 0.5f

    /** The way the screen below moves, compared to the one above */
    private const val PARALLAX = 4

    /** Starts fast and comes to rest slowly */
    private val easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    val enter: EnterTransition = slideInHorizontally(tween(DURATION, easing = easing)) { it }

    val exit: ExitTransition =
        slideOutHorizontally(tween(DURATION, easing = easing)) { -it / PARALLAX } +
                fadeOut(tween(DURATION, easing = easing), DIMMED)

    val popEnter = reveal(direction = 1, easing)
    val popExit = leave(direction = 1, easing)

    // The back gesture controls the progress, so the screen has to move exactly like the finger
    fun gestureEnter(swipeEdge: Int) = reveal(directionOf(swipeEdge), LinearEasing)
    fun gestureExit(swipeEdge: Int) = leave(directionOf(swipeEdge), LinearEasing)

    /** For things that move from one screen to the next */
    fun <T> glide(): FiniteAnimationSpec<T> = tween(DURATION, easing = easing)

    // The screens stay in place, so that only the shared things move. One disappears before the
    // other one appears, because their texts would overlap.
    private const val FADE_OUT = DURATION / 3
    val fadeExit = fadeOut(tween(FADE_OUT, easing = LinearEasing))
    val fadeEnter = fadeIn(tween(DURATION - FADE_OUT, delayMillis = FADE_OUT, easing = LinearEasing))

    // A button grows into a screen. Its size changes fast at first, so the contents are exchanged
    // while it is still small, and on the way back only when it is small again.
    private const val EXCHANGE = DURATION / 4
    val containerEnter = fadeIn(tween(EXCHANGE, easing = LinearEasing))
    val containerExit =
        fadeOut(tween(EXCHANGE, delayMillis = DURATION - EXCHANGE, easing = LinearEasing))
    val buttonEnter =
        fadeIn(tween(EXCHANGE, delayMillis = DURATION - EXCHANGE, easing = LinearEasing))
    val buttonExit = fadeOut(tween(EXCHANGE, easing = LinearEasing))

    /** The screen below a growing one stays in place. */
    val dim = fadeOut(tween(DURATION, easing = easing), DIMMED)
    val brighten = fadeIn(tween(DURATION, easing = easing), DIMMED)

    private fun directionOf(swipeEdge: Int) =
        if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1

    private fun reveal(direction: Int, easing: Easing): EnterTransition =
        slideInHorizontally(tween(DURATION, easing = easing)) { -direction * it / PARALLAX } +
                fadeIn(tween(DURATION, easing = easing), DIMMED)

    private fun leave(direction: Int, easing: Easing): ExitTransition =
        slideOutHorizontally(tween(DURATION, easing = easing)) { direction * it }
}
