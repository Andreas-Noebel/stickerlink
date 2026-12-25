package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import java.io.File

class ConverterUtils {

    companion object {
        // Stickers are 512 pixels wide, so large photos don't need to be decoded in full size
        private const val MAX_DECODED_SIZE = 1024

        fun scaleToTrayIcon(source: File, destination: File) {
            scaleInPlace(source, destination, 96, 96, Bitmap.CompressFormat.PNG, 90)
        }

        /**
         * Unlike BitmapFactory, ImageDecoder applies the rotation of camera photos and throws an
         * exception for incomplete files instead of returning an empty image.
         * Animations are left unchanged.
         */
        fun convertToWebPInplace(source: File) {
            if (isWebpFile(source) || isAnimatedGif(source))
                return
            val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longestSide = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize((longestSide / MAX_DECODED_SIZE).coerceAtLeast(1))
            }
            val outputStream = source.outputStream()
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            image.compress(format, 90, outputStream)
            outputStream.close()
            image.recycle()
        }

        private fun scaleInPlace(
            source: File,
            destination: File,
            dstWidth: Int,
            dstHeight: Int,
            format: Bitmap.CompressFormat,
            qualityHint: Int
        ) {
            val image = BitmapFactory.decodeFile(source.absolutePath)
            val scaledImage = Bitmap.createScaledBitmap(image, dstWidth, dstHeight, true)
            val outputStream = destination.outputStream()
            scaledImage.compress(format, qualityHint, outputStream)
            outputStream.close()
            scaledImage.recycle()
        }

        private fun isAnimatedGif(source: File) =
            GifDecoder.isGif(source) && GifDecoder.open(source).frameAmount > 1

        private fun isWebpFile(source: File): Boolean {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(source.absolutePath, o)
            return o.outMimeType == "image/webp"
        }
    }
}