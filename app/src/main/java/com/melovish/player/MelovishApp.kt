package com.melovish.player

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

class MelovishApp : Application(), ImageLoaderFactory {

    companion object {
        private const val ART_DISK_CACHE_MAX_BYTES = 64L * 1024L * 1024L // 64 MB cap
        private const val MAX_CRASH_LOG_CHARS = 12_000

        private val trimMemoryListeners = CopyOnWriteArrayList<(Int) -> Unit>()

        fun registerTrimMemoryListener(listener: (Int) -> Unit) {
            trimMemoryListeners.addIfAbsent(listener)
        }

        fun unregisterTrimMemoryListener(listener: (Int) -> Unit) {
            trimMemoryListeners.remove(listener)
        }
    }

    @Volatile
    private var isImageLoaderCreated: Boolean = false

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
                FileOutputStream(crashFile, false).use { fos ->
                    val buffered = BufferedWriter(OutputStreamWriter(fos, Charsets.UTF_8), 2048)
                    val bounded = BoundedCharWriter(buffered, MAX_CRASH_LOG_CHARS)
                    PrintWriter(bounded).use { pw ->
                        pw.println("=== Melovish Crash Report ===")
                        pw.println("Time: $timestamp")
                        pw.println("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        pw.println("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                        pw.println("Thread: ${thread.name}")
                        throwable.printStackTrace(pw)
                        pw.flush()
                    }
                }
            } catch (_: Throwable) {
                // Never allow crash logging itself to obscure the original exception
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        isImageLoaderCreated = true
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
            // Fixed 64 MB disk cache keeps covers instant without bloating storage on high-capacity phones
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("melovish_art_cache"))
                    .maxSizeBytes(ART_DISK_CACHE_MAX_BYTES)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Only hard-clear Coil RAM cache under real memory pressure (avoid wiping on brief app switches)
        if (isImageLoaderCreated &&
            (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE)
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

    private class BoundedCharWriter(
        private val delegate: Writer,
        private val maxChars: Int
    ) : Writer() {
        private var written = 0

        override fun write(cbuf: CharArray, off: Int, len: Int) {
            if (written >= maxChars || len <= 0) return
            val allowed = minOf(len, maxChars - written)
            delegate.write(cbuf, off, allowed)
            written += allowed
        }

        override fun flush() {
            delegate.flush()
        }

        override fun close() {
            delegate.close()
        }
    }
}
