package de.andreasnoebel.stickerlink.ui.create.components

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import kotlinx.serialization.json.Json

/** The settings of a sticker, and the ones before for undoing changes step by step. */
class EditHistory(
    initialEdit: StickerEdit,
    previousEdits: List<StickerEdit> = emptyList(),
    private val now: () -> Long = SystemClock::uptimeMillis
) {
    var edit by mutableStateOf(initialEdit)
        private set
    private val previous = mutableStateListOf<StickerEdit>().apply { addAll(previousEdits) }
    val canUndo get() = previous.isNotEmpty()

    private var lastKind: List<Any>? = null
    private var lastTime = 0L

    /**
     * Dragging and typing consist of many small changes, which are undone together.
     *
     * @param isSingleStep for a button, where each click is undone on its own
     */
    fun change(newEdit: StickerEdit, isSingleStep: Boolean = false) {
        if (newEdit == edit) return
        val kind = kindOfChange(edit, newEdit)
        val time = now()
        if (isSingleStep || kind != lastKind || time - lastTime > MAX_PAUSE) {
            previous += edit
            if (previous.size > MAX_STEPS) previous.removeAt(0)
        }
        lastKind = kind.takeUnless { isSingleStep }
        lastTime = time
        edit = newEdit
    }

    fun undo() {
        if (!canUndo) return
        edit = previous.removeAt(previous.lastIndex)
        lastKind = null
    }

    private fun kindOfChange(old: StickerEdit, new: StickerEdit) = listOf(
        old.zoom != new.zoom || old.offsetX != new.offsetX || old.offsetY != new.offsetY,
        old.shape != new.shape,
        old.drawing != new.drawing,
        old.padding != new.padding,
        old.borderWidth != new.borderWidth,
        old.borderColor != new.borderColor,
        old.trim.speed != new.trim.speed,
        old.trim.copy(speed = 1f) != new.trim.copy(speed = 1f),
        old.texts.size,
        new.texts.size
    ) + old.texts.zip(new.texts).flatMap { (old, new) ->
        listOf(
            old.content != new.content,
            old.color != new.color,
            old.outlineColor != new.outlineColor,
            old.font != new.font,
            // Two fingers change all of this at once
            old.size != new.size || old.rotation != new.rotation
                    || old.centerX != new.centerX || old.centerY != new.centerY
        )
    }

    companion object {
        private const val MAX_PAUSE = 1_000
        private const val MAX_STEPS = 50
        internal const val MAX_SAVED_LENGTH = 200_000

        val Saver = listSaver<EditHistory, String>(
            save = {
                // Android closes the app if too much is saved, and drawings can be large
                var length = 0
                (it.previous + it.edit).asReversed().map(Json::encodeToString)
                    .filterIndexed { index, json ->
                        length += json.length
                        index == 0 || length <= MAX_SAVED_LENGTH
                    }.asReversed()
            },
            restore = { saved ->
                val edits = saved.map { Json.decodeFromString<StickerEdit>(it) }
                EditHistory(edits.last(), edits.dropLast(1))
            }
        )
    }
}
