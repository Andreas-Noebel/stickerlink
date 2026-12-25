package de.andreasnoebel.stickerlink

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.addLastModifiedToFileCacheKey
import dagger.hilt.android.HiltAndroidApp
import de.andreasnoebel.stickerlink.libwebp.StickerFont

@HiltAndroidApp
class StickerLinkApplication : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        StickerFont.init(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .maxSizePercent(0.05)
                    .directory(cacheDir.resolve("image_cache"))
                    .build()
            }
            // A new tray icon replaces the file of the old one, which would still be shown otherwise
            .addLastModifiedToFileCacheKey(true)
            .build()
}
