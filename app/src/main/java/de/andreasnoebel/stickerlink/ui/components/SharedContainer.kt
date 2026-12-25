package de.andreasnoebel.stickerlink.ui.components

import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.SharedTransitionScope.SharedContentState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import de.andreasnoebel.stickerlink.ui.Transitions

/** Buttons that grow into the screen they open. */
enum class SharedContainer { NEW_PACK, SETTINGS }

/** For the button that opens a [ContainerScreen]. */
@Composable
fun Modifier.sharedButton(container: SharedContainer): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    return with(scope) {
        sharedBounds(
            rememberSharedContentState(container),
            LocalNavAnimatedContentScope.current,
            enter = Transitions.buttonEnter,
            exit = Transitions.buttonExit,
            boundsTransform = { _, _ -> Transitions.glide() },
            resizeMode = ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.Center),
            clipInOverlayDuringTransition = rememberContainerClip()
        )
    }
}

/** A whole screen that grows out of a button, and shrinks back into it when it is closed. */
@Composable
fun ContainerScreen(container: SharedContainer, content: @Composable () -> Unit) {
    val scope = LocalSharedTransitionScope.current ?: return content()
    val modifier = with(scope) {
        Modifier.sharedBounds(
            rememberSharedContentState(container),
            LocalNavAnimatedContentScope.current,
            enter = Transitions.containerEnter,
            exit = Transitions.containerExit,
            boundsTransform = { _, _ -> Transitions.glide() },
            // The screen keeps its layout and only gets smaller, as if it was further away
            resizeMode = ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = rememberContainerClip()
        )
    }
    Box(modifier) { content() }
}

@Composable
private fun rememberContainerClip(): OverlayClip {
    val screenWidth = LocalWindowInfo.current.containerSize.width
    return remember(screenWidth) { ContainerClip(screenWidth) }
}

/** Round like a button, with corners that only disappear shortly before it fills the screen. */
private class ContainerClip(private val screenWidth: Int) : OverlayClip {
    private val path = Path()

    override fun getClipPath(
        sharedContentState: SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density
    ): Path {
        val missing = (1 - bounds.width / screenWidth).coerceIn(0f, 1f)
        val radius = with(density) { 28.dp.toPx() } * (missing * 4).coerceAtMost(1f)
        path.reset()
        path.addRoundRect(RoundRect(bounds, CornerRadius(radius)))
        return path
    }
}
