package dev.jon.hyprtube

import android.app.Application
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.size.Precision
import dev.jon.hyprtube.extractor.SharedHttpClient
import dev.jon.hyprtube.local.LocalArtworkHelper
import dev.jon.hyprtube.local.LocalMediaArtFetcher
import okio.Path.Companion.toOkioPath
import java.io.File

class HyprTubeApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val cacheDir = File(cacheDir, "coil_thumbs")
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { SharedHttpClient.client }))
                add(LocalMediaArtFetcher.Factory(applicationContext))
            }
            // Generous bounded RAM budget: 40 MB + RGB_565 (~800-1000 unified-bucket covers in RAM so
            // switching between Ambient / Akira / Void never evicts or re-decodes thumbnails!)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(40L * 1024L * 1024L)
                    .build()
            }
            // Disk LRU budget: 64 MB so YouTube thumbnails remain cached across sessions & theme switches
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            // Downsample remote 720p/1080p YouTube thumbs directly to Compose slot dimensions (much lower RAM + faster decode)
            .precision(Precision.INEXACT)
            // Avoid 6-frame crossfade alpha-blending churn on every list item during fast flings
            .crossfade(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            runCatching {
                container.playerController.onTrimMemory()
                LocalArtworkHelper.trimMemory()
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                // On simple app switch, keep Coil thumbnail cache warm for 0ms return; only release storyboard frames
                container.playerController.onTrimMemory()
            }
        }
    }
}
