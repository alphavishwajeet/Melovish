package com.melovish.player

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

class MelovishApp : Application(), ImageLoaderFactory {

    companion object {
        private val trimMemoryListeners = CopyOnWriteArrayList<(Int) -> Unit>()

        fun registerTrimMemoryListener(listener: (Int) -> Unit) {
            if (!trimMemoryListeners.contains(listener)) {
                trimMemoryListeners.add(listener)
            }
        }

        fun unregisterTrimMemoryListener(listener: (Int) -> Unit) {
            trimMemoryListeners.remove(listener)
        }
    }

    override fun onCreate() {
        super.onCreate()
        installCrashShield()
    }

    private fun installCrashShield() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val crashFile = File(filesDir, "melovish_last_crash.log")
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val report = buildString {
                    appendLine("=== Melovish Crash Report ===")
                    appendLine("Time: $timestamp")
                    appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Thread: ${thread.name}")
                    appendLine(sw.toString().take(12_000))
                }
                crashFile.writeText(report, Charsets.UTF_8)
            } catch (_: Throwable) {
                // Never allow crash logging itself to obscure the original exception
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .crossfade(true)
            .allowHardware(true)
            .allowRgb565(true)
            // Balanced 15% heap cap leaves headroom for MusicManager art cache & Audio Studio PCM buffers
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .strongReferencesEnabled(true)
                    .build()
            }
            // Dedicated high-speed disk cache directory to keep device media covers persistent and instant
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("melovish_art_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            try {
                Coil.imageLoader(this).memoryCache?.clear()
            } catch (_: Exception) {}
        }
        trimMemoryListeners.forEach { listener ->
            try {
                listener(level)
            } catch (_: Exception) {}
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }
}
