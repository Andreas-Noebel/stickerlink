package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Draws single images the way they appear on a sticker. */
object StickerRenderer {
    const val STICKER_SIZE = 512

    init {
        System.loadLibrary("native_webp")
    }

    fun render(image: Bitmap, edit: StickerEdit = StickerEdit()): Bitmap {
        val source = shape(image, edit.shape)
        val inset = (edit.padding + edit.borderWidth).toFloat()
        val space = STICKER_SIZE - 2 * inset
        val scale = space * edit.zoom / max(source.width, source.height)
        val centerX = STICKER_SIZE / 2f + edit.offsetX * space
        val centerY = STICKER_SIZE / 2f + edit.offsetY * space
        val halfWidth = source.width * scale / 2
        val halfHeight = source.height * scale / 2
        val area = RectF(
            centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight
        )

        val sticker = Bitmap.createBitmap(STICKER_SIZE, STICKER_SIZE, Bitmap.Config.ARGB_8888)
        // Halving first keeps large images smooth
        val targetSize = max(area.width(), area.height())
        var scaled = source
        while (max(scaled.width, scaled.height) >= 2 * targetSize) {
            val half = Bitmap.createScaledBitmap(
                scaled, max(scaled.width / 2, 1), max(scaled.height / 2, 1), true
            )
            if (scaled !== image) scaled.recycle()
            scaled = half
        }
        Canvas(sticker).run {
            clipRect(inset, inset, STICKER_SIZE - inset, STICKER_SIZE - inset)
            drawBitmap(scaled, null, area, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        if (scaled !== image) scaled.recycle()

        if (edit.borderWidth > 0) {
            val color = edit.borderColor
            check(
                nativeDrawOutline(
                    sticker, edit.borderWidth,
                    Color.red(color), Color.green(color), Color.blue(color)
                )
            ) { "Border could not be drawn" }
        }
        if (edit.drawing.isNotEmpty()) draw(Canvas(sticker), edit.drawing)
        for (text in edit.texts) {
            layout(text)?.let { drawText(Canvas(sticker), it, text) }
        }
        return sticker
    }

    /** Returns the used part of an image, or the same bitmap if nothing has to be changed. */
    fun shape(image: Bitmap, shape: ImageShape): Bitmap {
        if (shape == ImageShape()) return image
        val (width, height) = shape.sizeOf(image.width, image.height)
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(90f * shape.quarterTurns)
        if (shape.isMirrored) canvas.scale(-1f, 1f)
        canvas.translate(
            -(shape.left + shape.right) / 2 * image.width,
            -(shape.top + shape.bottom) / 2 * image.height
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (shape.outline.isEmpty()) {
            canvas.drawBitmap(image, 0f, 0f, paint)
        } else {
            // Clipping would not give smooth edges
            paint.shader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            canvas.drawPath(
                smoothPath(shape.outline, image.width.toFloat(), image.height.toFloat()), paint
            )
        }
        return result
    }

    /** Lines drawn with a finger have many small corners, so curves connect the middles of them. */
    fun smoothPath(outline: List<Float>, width: Float, height: Float) = Path().apply {
        val points = outline.chunked(2) { (x, y) -> x * width to y * height }
        points.forEachIndexed { index, (x, y) ->
            val (nextX, nextY) = points[(index + 1) % points.size]
            if (index == 0) {
                val (lastX, lastY) = points.last()
                moveTo((lastX + x) / 2, (lastY + y) / 2)
            }
            quadTo(x, y, (x + nextX) / 2, (y + nextY) / 2)
        }
        close()
    }

    private fun draw(canvas: Canvas, lines: List<DrawnLine>) {
        // On a layer of its own, so that the eraser does not remove the image
        val layer = canvas.saveLayer(null, null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (line in lines) {
            paint.color = line.color
            paint.strokeWidth = line.width.toFloat()
            paint.xfermode = if (line.isEraser) eraser else null
            val points = line.points.map { it * STICKER_SIZE }.chunked(2)
            val (startX, startY) = points.first()
            if (points.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(startX, startY, line.width / 2f, paint)
                continue
            }
            paint.style = Paint.Style.STROKE
            val path = Path()
            path.moveTo(startX, startY)
            for ((point, next) in points.zipWithNext()) {
                val (x, y) = point
                val (nextX, nextY) = next
                path.quadTo(x, y, (x + nextX) / 2, (y + nextY) / 2)
            }
            val (endX, endY) = points.last()
            path.lineTo(endX, endY)
            canvas.drawPath(path, paint)
        }
        canvas.restoreToCount(layer)
    }

    /** Moves the text back into the sticker if a part of it is outside. */
    fun keepInside(text: StickerText): StickerText {
        val layout = layout(text) ?: return text
        val angle = Math.toRadians(text.rotation.toDouble())
        val sin = abs(sin(angle)).toFloat()
        val cos = abs(cos(angle)).toFloat()
        val width = layout.contentWidth * cos + layout.height * sin
        val height = layout.contentWidth * sin + layout.height * cos
        val marginX = (width / 2 / STICKER_SIZE).coerceAtMost(0.5f)
        val marginY = (height / 2 / STICKER_SIZE).coerceAtMost(0.5f)
        return text.copy(
            centerX = text.centerX.coerceIn(marginX, 1 - marginX),
            centerY = text.centerY.coerceIn(marginY, 1 - marginY)
        )
    }

    /** Returns the area that is covered by a text, or null if it is blank. */
    fun areaOf(text: StickerText): TextArea? {
        val layout = layout(text) ?: return null
        val position = keepInside(text)
        return TextArea(
            position.centerX, position.centerY,
            layout.contentWidth / STICKER_SIZE, layout.height.toFloat() / STICKER_SIZE,
            text.rotation
        )
    }

    private fun drawText(canvas: Canvas, layout: StaticLayout, text: StickerText) {
        val position = keepInside(text)
        canvas.translate(position.centerX * STICKER_SIZE, position.centerY * STICKER_SIZE)
        canvas.rotate(text.rotation)
        canvas.translate(-layout.width / 2f, -layout.height / 2f)
        // Readable on every image, because either the letters or their outline stand out
        layout.paint.color = text.outlineColor
            ?: if (Color.luminance(text.color) > 0.5f) Color.BLACK else Color.WHITE
        layout.paint.style = Paint.Style.STROKE
        layout.draw(canvas)
        layout.paint.color = text.color
        layout.paint.style = Paint.Style.FILL
        layout.draw(canvas)
    }

    private fun layout(text: StickerText): StaticLayout? {
        val content = text.content.trim()
        if (content.isEmpty()) return null
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = text.font.typeface
            strokeJoin = Paint.Join.ROUND
        }
        fun setSize(size: Float) {
            paint.textSize = size
            paint.strokeWidth = size * OUTLINE_WIDTH
        }
        setSize(text.size.toFloat())
        val space = STICKER_SIZE - 2 * paint.strokeWidth
        val longestWord = content.split(whitespace).maxOf { paint.measureText(it) }
        if (longestWord > space) setSize(text.size * space / longestWord * 0.99f)

        fun build() = StaticLayout.Builder
            .obtain(content, 0, content.length, paint, STICKER_SIZE - 2 * paint.strokeWidth.toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()

        var layout = build()
        while (layout.height > STICKER_SIZE) {
            setSize(paint.textSize * 0.9f)
            layout = build()
        }
        return layout
    }

    private val StaticLayout.contentWidth
        get() = (0 until lineCount).maxOf { getLineWidth(it) } + paint.strokeWidth

    private val eraser = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    private val whitespace = Regex("\\s+")

    /** As a fraction of the font size. Half of it is covered by the letters. */
    private const val OUTLINE_WIDTH = 0.16f

    private external fun nativeDrawOutline(
        bitmap: Bitmap, width: Int, red: Int, green: Int, blue: Int
    ): Boolean
}
