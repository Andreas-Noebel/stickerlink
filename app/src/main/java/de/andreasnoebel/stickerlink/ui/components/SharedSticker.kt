package de.andreasnoebel.stickerlink.ui.components

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import de.andreasnoebel.stickerlink.ui.Transitions

/** Null if a screen is shown on its own, for example in a preview. */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * Lets a sticker move to its place on the next screen, if that shows the same one.
 *
 * Both images are visible on the way, because the new one still has to be loaded.
 *
 * @param path of the image
 */
@Composable
fun Modifier.sharedSticker(path: String?): Modifier {
    val scope = LocalSharedTransitionScope.current
    if (scope == null || path == null) return this
    return with(scope) {
        sharedBounds(
            rememberSharedContentState(path),
            LocalNavAnimatedContentScope.current,
            enter = fadeIn(Transitions.glide()),
            exit = fadeOut(Transitions.glide()),
            boundsTransform = { _, _ -> Transitions.glide() }
        )
    }
}
