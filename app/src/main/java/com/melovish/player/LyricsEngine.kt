package com.melovish.player

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.Base64
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

// Hoisted shapes & brushes (zero per-frame allocations during 120Hz/165Hz+ scroll & 3D flip)
private val LyricsSheetShape28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val LyricsCapsuleShape16 = RoundedCornerShape(16.dp)
private val LyricsLineShape12 = RoundedCornerShape(12.dp)
private val LyricsPillShape10 = RoundedCornerShape(10.dp)
private val LyricsHandleShape3 = RoundedCornerShape(3.dp)

private val LyricsBackdropScrimBrush = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.58f),
        Color.Black.copy(alpha = 0.44f),
        Color.Black.copy(alpha = 0.68f)
    )
)
private val LyricsPlainFadeMaskBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.12f to Color.Black,
    0.88f to Color.Black,
    1.0f to Color.Transparent
)
private val LyricsSyncedFadeMaskBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.16f to Color.Black,
    0.84f to Color.Black,
    1.0f to Color.Transparent
)
private val LyricsRemoveChipBorderBrush = Brush.linearGradient(
    listOf(Color(0x66EF4444), Color(0x33EF4444))
)

// =========================================================================
// 📌 MODELS & ZERO-ALLOCATION LRC PARSER
// =========================================================================

@Immutable
data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

enum class LyricsProviderSource(val label: String) {
    LOCAL("Local / Saved"),
    LRCLIB("LRCLIB"),
    KUGOU("KuGou"),
    NETEASE("NetEase"),
    LYRICS_PLUS("LyricsPlus"),
    LYRICS_OVH("Lyrics.ovh"),
    MANUAL("Custom")
}

@Immutable
data class LyricsRecord(
    val rawText: String,
    val source: LyricsProviderSource,
    val isSynced: Boolean,
    val isSavedLocally: Boolean,
    val syncedLines: ImmutableList<SyncedLyricLine> = persistentListOf(),
    val matchedTitle: String = "",
    val matchedArtist: String = ""
)

@Immutable
data class LyricsSaveResult(
    val savedToSidecarLrc: Boolean,
    val pathLabel: String
)

object MelovishLrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val ENHANCED_WORD_TAG_REGEX = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val METADATA_TAG_REGEX = Regex("""^\[(?:ar|ti|al|by|offset|length|re|ve|au|lr):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ImmutableList<SyncedLyricLine> {
        if (raw.isBlank()) return persistentListOf()
        val parsed = ArrayList<SyncedLyricLine>(48)
        raw.lineSequence().forEach { originalLine ->
            val trimmed = originalLine.trim()
            if (trimmed.isEmpty() || METADATA_TAG_REGEX.matches(trimmed)) return@forEach
            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val cleanText = trimmed
                    .replace(TIMESTAMP_REGEX, "")
                    .replace(ENHANCED_WORD_TAG_REGEX, "")
                    .trim()
                if (cleanText.isNotBlank()) {
                    for (m in matches) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val frac = m.groupValues[3]
                        val ms = when (frac.length) {
                            1 -> (frac.toLongOrNull() ?: 0L) * 100L
                            2 -> (frac.toLongOrNull() ?: 0L) * 10L
                            3 -> frac.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        parsed.add(SyncedLyricLine((min * 60_000L) + (sec * 1_000L) + ms, cleanText))
                    }
                }
            }
        }
        if (parsed.isEmpty()) return persistentListOf()
        parsed.sortBy { it.timeMs }
        return parsed.toImmutableList()
    }

    /**
     * O(log N) binary search returning the last line whose timestamp <= positionMs.
     */
    fun findActiveLineIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines[0].timeMs) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun isSyncedLrc(raw: String): Boolean = TIMESTAMP_REGEX.containsMatchIn(raw)
}

// =========================================================================
// 📌 MULTI-PROVIDER ONLINE LYRICS ENGINE (LRCLIB + FALLBACK CASCADE)
// =========================================================================

@UnstableApi
object MelovishLyricsRepository {
    private const val PREFS_NAME = "melovish_lyrics_engine_v1"
    private const val LYRICS_DIR_NAME = "melovish_lyrics_cache"
    private const val USER_AGENT = "Melovish/${BuildConfig.VERSION_NAME} (https://melovish.player)"
    private const val CONNECT_TIMEOUT_MS = 3500
    private const val READ_TIMEOUT_MS = 4500

    private val ramCache = LruCache<Long, LyricsRecord>(64)
    private val notFoundSessionIds = ConcurrentHashMap.newKeySet<Long>()
    private val junkBracketRegex = Regex("""[\(\[\{][^)\]}]*(?:official|video|audio|lyric|hd|4k|full\s*song|320\s*kbps|128\s*kbps|pagal|djmaza|mr-jatt|pendujatt|songspk|mp3|feat\.|ft\.)[^)\]}]*[\)\]\}]""", RegexOption.IGNORE_CASE)
    private val trailingFeatRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s{2,}""")

    init {
        MelovishApp.registerTrimMemoryListener { level ->
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE
            ) {
                ramCache.evictAll()
                notFoundSessionIds.clear()
            }
        }
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun getAppLyricsFile(context: Context, songId: Long): File {
        val dir = File(context.applicationContext.filesDir, LYRICS_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$songId.lrc")
    }

    fun getCachedFromRam(songId: Long): LyricsRecord? = ramCache.get(songId)

    fun getSyncOffsetMs(context: Context, songId: Long): Long {
        return getPrefs(context).getLong("offset_$songId", 0L).coerceIn(-15_000L, 15_000L)
    }

    fun setSyncOffsetMs(context: Context, songId: Long, offsetMs: Long) {
        val clamped = offsetMs.coerceIn(-15_000L, 15_000L)
        getPrefs(context).edit().putLong("offset_$songId", clamped).apply()
    }

    fun cleanQueryMetadata(raw: String): String {
        var s = BulkRenamerEngine.cleanDownloadJunk(raw)
        s = junkBracketRegex.replace(s, " ")
        s = trailingFeatRegex.replace(s, "")
        s = s.replace('_', ' ').replace('|', ' ')
        s = multiSpaceRegex.replace(s, " ").trim()
        return s
    }

    // 1. Load local/saved lyrics first (Zero network)
    suspend fun loadLocalLyrics(
        context: Context,
        manager: MusicManager,
        song: Song
    ): LyricsRecord? = withContext(Dispatchers.IO) {
        ramCache.get(song.id)?.let { return@withContext it }

        // Check app saved .lrc file first
        val appFile = getAppLyricsFile(context, song.id)
        if (appFile.exists() && appFile.canRead()) {
            try {
                val text = appFile.readText(Charsets.UTF_8).trim()
                if (text.isNotBlank()) {
                    val srcName = getPrefs(context).getString("source_${song.id}", LyricsProviderSource.LOCAL.name)
                    val source = try {
                        LyricsProviderSource.valueOf(srcName ?: LyricsProviderSource.LOCAL.name)
                    } catch (_: Exception) {
                        LyricsProviderSource.LOCAL
                    }
                    val lines = MelovishLrcParser.parse(text)
                    val record = LyricsRecord(
                        rawText = text,
                        source = source,
                        isSynced = lines.isNotEmpty(),
                        isSavedLocally = true,
                        syncedLines = lines,
                        matchedTitle = song.title,
                        matchedArtist = song.artist
                    )
                    notFoundSessionIds.remove(song.id)
                    ramCache.put(song.id, record)
                    return@withContext record
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }

        // Fall back to MusicManager (custom prefs, sidecar .lrc next to track, embedded ID3)
        val existing = manager.loadLyricsForSong(song)
        if (!existing.isNullOrBlank()) {
            val lines = MelovishLrcParser.parse(existing)
            val record = LyricsRecord(
                rawText = existing,
                source = LyricsProviderSource.LOCAL,
                isSynced = lines.isNotEmpty(),
                isSavedLocally = true,
                syncedLines = lines,
                matchedTitle = song.title,
                matchedArtist = song.artist
            )
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, record)
            return@withContext record
        }
        null
    }

    // 2. Save lyrics locally (App cache + MusicManager + Sidecar .lrc beside track when writable)
    suspend fun saveLyricsLocally(
        context: Context,
        manager: MusicManager,
        song: Song,
        rawText: String,
        source: LyricsProviderSource
    ): LyricsSaveResult = withContext(Dispatchers.IO) {
        val clean = rawText.trim()
        val lines = MelovishLrcParser.parse(clean)
        val record = LyricsRecord(
            rawText = clean,
            source = source,
            isSynced = lines.isNotEmpty(),
            isSavedLocally = true,
            syncedLines = lines,
            matchedTitle = song.title,
            matchedArtist = song.artist
        )
        notFoundSessionIds.remove(song.id)
        ramCache.put(song.id, record)

        // Save in app private .lrc store & MusicManager prefs
        try {
            getAppLyricsFile(context, song.id).writeText(clean, Charsets.UTF_8)
            getPrefs(context).edit().putString("source_${song.id}", source.name).apply()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }
        manager.saveCustomLyrics(song.id, clean)

        // Attempt to also write sidecar .lrc next to the audio file on device storage
        var wroteSidecar = false
        var label = "Saved inside Melovish"
        try {
            if (song.path.isNotBlank()) {
                val audioFile = File(song.path)
                val parent = audioFile.parentFile
                if (parent != null && parent.exists() && parent.canWrite()) {
                    val sidecar = File(parent, "${audioFile.nameWithoutExtension}.lrc")
                    sidecar.writeText(clean, Charsets.UTF_8)
                    wroteSidecar = true
                    label = "Saved ${sidecar.name}"
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
        }

        LyricsSaveResult(savedToSidecarLrc = wroteSidecar, pathLabel = label)
    }

    // 3. Remove saved & cached lyrics for a song
    suspend fun removeLyricsForSong(
        context: Context,
        manager: MusicManager,
        song: Song
    ) = withContext(Dispatchers.IO) {
        ramCache.remove(song.id)
        notFoundSessionIds.remove(song.id)
        manager.saveCustomLyrics(song.id, "")
        try {
            val appFile = getAppLyricsFile(context, song.id)
            if (appFile.exists()) appFile.delete()
        } catch (_: Exception) {}

        try {
            getPrefs(context).edit()
                .remove("source_${song.id}")
                .remove("offset_${song.id}")
                .apply()
        } catch (_: Exception) {}

        // Also delete sidecar .lrc if writable
        try {
            if (song.path.isNotBlank()) {
                val audioFile = File(song.path)
                val sidecar = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
                if (sidecar.exists() && sidecar.canWrite()) {
                    sidecar.delete()
                }
            }
        } catch (_: Exception) {}
    }

    // 4. Online Multi-Provider Waterfall Fetch (LRCLIB -> KuGou -> NetEase -> LyricsPlus -> Lyrics.ovh)
    suspend fun fetchOnlineLyrics(
        song: Song,
        customTitle: String? = null,
        customArtist: String? = null,
        bypassNegativeCache: Boolean = false,
        onStatusUpdate: (String) -> Unit = {}
    ): LyricsRecord? = withContext(Dispatchers.IO) {
        val isCustomQuery = !customTitle.isNullOrBlank() || !customArtist.isNullOrBlank()
        if (!bypassNegativeCache && !isCustomQuery && song.id in notFoundSessionIds) {
            return@withContext null
        }
        if (bypassNegativeCache || isCustomQuery) {
            notFoundSessionIds.remove(song.id)
        }

        suspend fun notifyStatus(msg: String) {
            coroutineContext.ensureActive()
            withContext(Dispatchers.Main.immediate) {
                onStatusUpdate(msg)
            }
        }

        val rawTitle = customTitle?.takeIf { it.isNotBlank() } ?: song.title
        val rawArtist = customArtist?.takeIf { it.isNotBlank() } ?: song.artist

        val cleanTitle = cleanQueryMetadata(rawTitle).ifBlank { rawTitle.trim() }
        val cleanArtist = cleanQueryMetadata(rawArtist).let {
            if (it.equals("Unknown Artist", ignoreCase = true) || it.equals("Unknown", ignoreCase = true)) "" else it
        }
        val cleanAlbum = cleanQueryMetadata(song.album).let {
            if (it.equals("Single", ignoreCase = true) || it.equals("Unknown", ignoreCase = true)) "" else it
        }
        val durationSec = (song.duration / 1000L).coerceAtLeast(0L)

        var bestPlainFallback: LyricsRecord? = null

        // Provider 1: LRCLIB Exact + Search (Best synced & global + Bollywood accuracy)
        notifyStatus("Searching LRCLIB...")
        val lrcLibExact = fetchFromLrcLibExact(cleanTitle, cleanArtist, cleanAlbum, durationSec)
        if (lrcLibExact != null && lrcLibExact.isSynced) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, lrcLibExact)
            return@withContext lrcLibExact
        }
        if (lrcLibExact != null) bestPlainFallback = lrcLibExact

        coroutineContext.ensureActive()
        val lrcLibSearch = fetchFromLrcLibSearch(cleanTitle, cleanArtist, durationSec)
        if (lrcLibSearch != null && lrcLibSearch.isSynced) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, lrcLibSearch)
            return@withContext lrcLibSearch
        }
        if (bestPlainFallback == null && lrcLibSearch != null) bestPlainFallback = lrcLibSearch

        // Provider 2: KuGou (Huge synced .lrc database for Bollywood, Punjabi & Asian/global tracks)
        notifyStatus("Trying KuGou synced lyrics...")
        val kugou = fetchFromKuGou(cleanTitle, cleanArtist, song.duration)
        if (kugou != null && kugou.isSynced) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, kugou)
            return@withContext kugou
        }
        if (bestPlainFallback == null && kugou != null) bestPlainFallback = kugou

        // Provider 3: NetEase Cloud Music (Wide synced .lrc fallback)
        notifyStatus("Trying NetEase lyrics...")
        val netease = fetchFromNetEase(cleanTitle, cleanArtist, song.duration)
        if (netease != null && netease.isSynced) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, netease)
            return@withContext netease
        }
        if (bestPlainFallback == null && netease != null) bestPlainFallback = netease

        // Provider 4: LyricsPlus / BetterLyrics (Metadata synced fallback)
        notifyStatus("Trying LyricsPlus...")
        val lyricsPlus = fetchFromLyricsPlus(cleanTitle, cleanArtist, cleanAlbum, durationSec)
        if (lyricsPlus != null && lyricsPlus.isSynced) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, lyricsPlus)
            return@withContext lyricsPlus
        }
        if (bestPlainFallback == null && lyricsPlus != null) bestPlainFallback = lyricsPlus

        // Return plain lyrics from earlier providers if available before trying plain-only Lyrics.ovh
        if (bestPlainFallback != null) {
            notFoundSessionIds.remove(song.id)
            ramCache.put(song.id, bestPlainFallback)
            return@withContext bestPlainFallback
        }

        // Provider 5: Lyrics.ovh (Plain-text final fallback)
        if (cleanArtist.isNotBlank()) {
            notifyStatus("Trying Lyrics.ovh...")
            val ovh = fetchFromLyricsOvh(cleanTitle, cleanArtist)
            if (ovh != null) {
                notFoundSessionIds.remove(song.id)
                ramCache.put(song.id, ovh)
                return@withContext ovh
            }
        }

        if (!isCustomQuery) {
            notFoundSessionIds.add(song.id)
        }
        null
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGetString(
        urlStr: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, text/plain, */*")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun fetchFromLrcLibExact(
        title: String,
        artist: String,
        album: String,
        durationSec: Long
    ): LyricsRecord? {
        if (title.isBlank() || artist.isBlank()) return null
        val sb = StringBuilder("https://lrclib.net/api/get?track_name=${urlEncode(title)}&artist_name=${urlEncode(artist)}")
        if (album.isNotBlank()) sb.append("&album_name=${urlEncode(album)}")
        if (durationSec > 0L) sb.append("&duration=$durationSec")

        val body = httpGetString(sb.toString()) ?: return null
        return try {
            val obj = JSONObject(body)
            parseLrcLibJsonObject(obj)
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLrcLibSearch(
        title: String,
        artist: String,
        durationSec: Long
    ): LyricsRecord? {
        if (title.isBlank()) return null
        val q = if (artist.isNotBlank()) "$title $artist" else title
        val url = "https://lrclib.net/api/search?q=${urlEncode(q)}"
        val body = httpGetString(url) ?: return null

        return try {
            val arr = JSONArray(body)
            if (arr.length() == 0) {
                // Retry title-only search if artist tag was noisy
                if (artist.isNotBlank()) {
                    val retryBody = httpGetString("https://lrclib.net/api/search?q=${urlEncode(title)}") ?: return null
                    val retryArr = JSONArray(retryBody)
                    pickBestLrcLibCandidate(retryArr, durationSec)
                } else {
                    null
                }
            } else {
                pickBestLrcLibCandidate(arr, durationSec)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun pickBestLrcLibCandidate(arr: JSONArray, targetDurationSec: Long): LyricsRecord? {
        var bestSynced: Pair<LyricsRecord, Long>? = null
        var bestPlain: Pair<LyricsRecord, Long>? = null

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val record = parseLrcLibJsonObject(obj) ?: continue
            val itemDur = obj.optDouble("duration", -1.0).toLong()
            val diff = if (targetDurationSec > 0L && itemDur > 0L) abs(itemDur - targetDurationSec) else 999L

            if (record.isSynced) {
                if (bestSynced == null || diff < bestSynced.second) {
                    bestSynced = record to diff
                }
            } else {
                if (bestPlain == null || diff < bestPlain.second) {
                    bestPlain = record to diff
                }
            }
        }
        return bestSynced?.first ?: bestPlain?.first
    }

    private fun parseLrcLibJsonObject(obj: JSONObject): LyricsRecord? {
        if (obj.optBoolean("instrumental", false)) return null
        val synced = obj.optString("syncedLyrics", "").trim().takeIf { it != "null" && it.isNotBlank() }
        val plain = obj.optString("plainLyrics", "").trim().takeIf { it != "null" && it.isNotBlank() }
        val chosen = synced ?: plain ?: return null
        val lines = MelovishLrcParser.parse(chosen)
        return LyricsRecord(
            rawText = chosen,
            source = LyricsProviderSource.LRCLIB,
            isSynced = lines.isNotEmpty(),
            isSavedLocally = false,
            syncedLines = lines,
            matchedTitle = obj.optString("trackName", ""),
            matchedArtist = obj.optString("artistName", "")
        )
    }

    private fun fetchFromKuGou(title: String, artist: String, durationMs: Long): LyricsRecord? {
        if (title.isBlank()) return null
        val keyword = if (artist.isNotBlank()) "$title $artist" else title
        val durParam = if (durationMs > 0L) "&duration=$durationMs" else ""
        val searchUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${urlEncode(keyword)}$durParam"
        val searchBody = httpGetString(searchUrl) ?: return null

        return try {
            val root = JSONObject(searchBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val first = candidates.optJSONObject(0) ?: return null
            val id = first.optString("id", "")
            val accessKey = first.optString("accesskey", "")
            if (id.isBlank() || accessKey.isBlank()) return null

            val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8"
            val dlBody = httpGetString(dlUrl) ?: return null
            val dlObj = JSONObject(dlBody)
            val encoded = dlObj.optString("content", "")
            if (encoded.isBlank()) return null

            val decodedBytes = Base64.decode(encoded, Base64.DEFAULT)
            val rawLrc = String(decodedBytes, Charsets.UTF_8).trim()
            if (rawLrc.isBlank()) return null

            val lines = MelovishLrcParser.parse(rawLrc)
            LyricsRecord(
                rawText = rawLrc,
                source = LyricsProviderSource.KUGOU,
                isSynced = lines.isNotEmpty(),
                isSavedLocally = false,
                syncedLines = lines,
                matchedTitle = first.optString("song", title),
                matchedArtist = first.optString("singer", artist)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromNetEase(title: String, artist: String, durationMs: Long): LyricsRecord? {
        if (title.isBlank()) return null
        val keyword = if (artist.isNotBlank()) "$title $artist" else title
        val searchUrl = "https://music.163.com/api/search/get?type=1&limit=5&s=${urlEncode(keyword)}"
        val headers = mapOf("Referer" to "https://music.163.com/")
        val searchBody = httpGetString(searchUrl, headers) ?: return null

        return try {
            val songsArr = JSONObject(searchBody)
                .optJSONObject("result")
                ?.optJSONArray("songs") ?: return null
            if (songsArr.length() == 0) return null

            var bestId = -1L
            var bestDiff = Long.MAX_VALUE
            var bestTitle = title
            for (i in 0 until songsArr.length()) {
                val item = songsArr.optJSONObject(i) ?: continue
                val sid = item.optLong("id", -1L)
                if (sid <= 0L) continue
                val dur = item.optLong("duration", 0L)
                val diff = if (durationMs > 0L && dur > 0L) abs(dur - durationMs) else i.toLong() * 1000L
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestId = sid
                    bestTitle = item.optString("name", title)
                }
            }
            if (bestId <= 0L) return null

            val lyricUrl = "https://music.163.com/api/song/lyric?id=$bestId&lv=1&tv=-1"
            val lyricBody = httpGetString(lyricUrl, headers) ?: return null
            val rawLrc = JSONObject(lyricBody)
                .optJSONObject("lrc")
                ?.optString("lyric", "")
                ?.trim()
                ?: return null
            if (rawLrc.isBlank()) return null

            val lines = MelovishLrcParser.parse(rawLrc)
            LyricsRecord(
                rawText = rawLrc,
                source = LyricsProviderSource.NETEASE,
                isSynced = lines.isNotEmpty(),
                isSavedLocally = false,
                syncedLines = lines,
                matchedTitle = bestTitle,
                matchedArtist = artist
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLyricsPlus(
        title: String,
        artist: String,
        album: String,
        durationSec: Long
    ): LyricsRecord? {
        if (title.isBlank()) return null
        val sb = StringBuilder("https://lyricsplus.binimum.org/v2/lyrics/get?title=${urlEncode(title)}")
        if (artist.isNotBlank()) sb.append("&artist=${urlEncode(artist)}")
        if (album.isNotBlank()) sb.append("&album=${urlEncode(album)}")
        if (durationSec > 0L) sb.append("&duration=$durationSec")

        val body = httpGetString(sb.toString()) ?: return null
        return try {
            val root = JSONObject(body)
            val lyricsArr = root.optJSONArray("lyrics") ?: return null
            if (lyricsArr.length() == 0) return null

            val lrcBuilder = StringBuilder()
            for (i in 0 until lyricsArr.length()) {
                val lineObj = lyricsArr.optJSONObject(i) ?: continue
                val text = lineObj.optString("text", "").trim()
                if (text.isBlank()) continue
                val timeMs = lineObj.optLong("time", -1L)
                if (timeMs >= 0L) {
                    val mins = timeMs / 60_000L
                    val secs = (timeMs % 60_000L) / 1_000L
                    val centis = (timeMs % 1_000L) / 10L
                    lrcBuilder.append(String.format(Locale.US, "[%02d:%02d.%02d] %s\n", mins, secs, centis, text))
                } else {
                    lrcBuilder.append(text).append('\n')
                }
            }
            val raw = lrcBuilder.toString().trim()
            if (raw.isBlank()) return null
            val lines = MelovishLrcParser.parse(raw)
            LyricsRecord(
                rawText = raw,
                source = LyricsProviderSource.LYRICS_PLUS,
                isSynced = lines.isNotEmpty(),
                isSavedLocally = false,
                syncedLines = lines,
                matchedTitle = title,
                matchedArtist = artist
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLyricsOvh(title: String, artist: String): LyricsRecord? {
        if (title.isBlank() || artist.isBlank()) return null
        val encArtist = urlEncode(artist).replace("+", "%20")
        val encTitle = urlEncode(title).replace("+", "%20")
        val body = httpGetString("https://api.lyrics.ovh/v1/$encArtist/$encTitle") ?: return null
        return try {
            val raw = JSONObject(body).optString("lyrics", "").trim()
            if (raw.isBlank()) return null
            LyricsRecord(
                rawText = raw,
                source = LyricsProviderSource.LYRICS_OVH,
                isSynced = false,
                isSavedLocally = false,
                syncedLines = persistentListOf(),
                matchedTitle = title,
                matchedArtist = artist
            )
        } catch (_: Exception) {
            null
        }
    }
}

// =========================================================================
// 📌 3D LIQUID GLASS ALBUM ART <-> CENTERED SYNCED LYRICS FLIP STAGE
// =========================================================================

/**
 * Wraps any album-art container across all 7 player layouts.
 * - Long-press & hold on album art flips cleanly (3D Y-axis spring) to Centered Synced Lyrics.
 * - Auto-fetches online lyrics ONLY when entering lyrics mode (never during normal playback).
 * - Long-press & hold anywhere on the lyrics stage flips smoothly back to album art.
 * - Preserves double-tap left/right 10s seek on the album art surface.
 */
@UnstableApi
@Composable
fun AlbumArtImmersiveLyricsStage(
    song: Song,
    artBitmap: Bitmap?,
    manager: MusicManager,
    isLyricsFlipped: Boolean,
    onToggleLyricsFlip: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    clipShape: Shape,
    modifier: Modifier = Modifier,
    frontContent: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current.density
    val latestOnToggle by rememberUpdatedState(onToggleLyricsFlip)
    val latestOnLeft by rememberUpdatedState(onDoubleTapLeft)
    val latestOnRight by rememberUpdatedState(onDoubleTapRight)

    val flipRotation by animateFloatAsState(
        targetValue = if (isLyricsFlipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "melovishArtLyricsFlip"
    )
    val showingBack = flipRotation >= 90f

    Box(
        modifier = modifier
            .graphicsLayer {
                rotationY = flipRotation
                cameraDistance = 14f * density
            }
            .clip(clipShape)
            .pointerInput(song.id, showingBack) {
                detectTapGestures(
                    onLongPress = {
                        manager.triggerHapticFeedback(true)
                        latestOnToggle()
                    },
                    onDoubleTap = { tapOffset ->
                        if (!showingBack) {
                            manager.triggerHapticFeedback(true)
                            if (tapOffset.x < size.width / 2f) {
                                latestOnLeft()
                            } else {
                                latestOnRight()
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (!showingBack) {
            frontContent()
        } else {
            // Un-mirror back face so centered text reads naturally
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
            ) {
                ImmersiveCenteredLyricsCard(
                    song = song,
                    artBitmap = artBitmap,
                    manager = manager,
                    onRequestFlipBack = onToggleLyricsFlip
                )
            }
        }
    }
}

// Isolated leaf composable so status/sync/fetch recompositions never re-invalidate the GPU blur node
@Composable
private fun BlurredLyricsBackdrop(artBitmap: Bitmap?) {
    val safeBmp = artBitmap?.takeIf { !it.isRecycled }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F1D))
    ) {
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .graphicsLayer { alpha = 0.85f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LyricsBackdropScrimBrush)
        )
    }
}

@UnstableApi
@Composable
private fun ImmersiveCenteredLyricsCard(
    song: Song,
    artBitmap: Bitmap?,
    manager: MusicManager,
    onRequestFlipBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = manager.accentColor

    var record by remember(song.id) { mutableStateOf(MelovishLyricsRepository.getCachedFromRam(song.id)) }
    var isFetching by remember(song.id) { mutableStateOf(false) }
    var statusText by remember(song.id) { mutableStateOf("Loading lyrics...") }
    var syncOffsetMs by remember(song.id) { mutableLongStateOf(MelovishLyricsRepository.getSyncOffsetMs(context, song.id)) }
    var fetchEpoch by remember(song.id) { mutableIntStateOf(0) }
    var wasRemovedManually by remember(song.id) { mutableStateOf(false) }

    // Auto-fetch ONLY when lyrics mode is active for this song
    LaunchedEffect(song.id, fetchEpoch) {
        if (wasRemovedManually && fetchEpoch == 0) return@LaunchedEffect
        isFetching = true
        statusText = "Checking local lyrics..."
        val local = if (fetchEpoch == 0) {
            MelovishLyricsRepository.loadLocalLyrics(context, manager, song)
        } else {
            null
        }
        if (local != null) {
            record = local
            isFetching = false
            return@LaunchedEffect
        }

        statusText = "Searching LRCLIB..."
        val fetched = MelovishLyricsRepository.fetchOnlineLyrics(
            song = song,
            bypassNegativeCache = fetchEpoch > 0,
            onStatusUpdate = { st -> statusText = st }
        )
        record = fetched
        isFetching = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BlurredLyricsBackdrop(artBitmap = artBitmap)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Minimal Source Pill + Hold Hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(LyricsPillShape10)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), LyricsPillShape10)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    val badge = when {
                        isFetching -> "Syncing..."
                        record != null -> "${record!!.source.label}${if (record!!.isSynced) " • Synced" else ""}"
                        else -> "Lyrics"
                    }
                    Text(
                        text = badge,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Text(
                    text = "Hold to flip back",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Center Stage: Isolated Synced Lyrics / Plain Lyrics / Empty State
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isFetching -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.6.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = statusText,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    record != null && record!!.syncedLines.isNotEmpty() -> {
                        // Leaf composable isolates 120ms position updates from parent layout
                        CenteredSyncedLyricsList(
                            song = song,
                            lines = record!!.syncedLines,
                            syncOffsetMs = syncOffsetMs,
                            manager = manager,
                            accent = accent,
                            onLongPressFlipBack = onRequestFlipBack
                        )
                    }

                    record != null && record!!.rawText.isNotBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = LyricsPlainFadeMaskBrush,
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 22.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = record!!.rawText,
                                color = Color.White.copy(alpha = 0.94f),
                                fontSize = 15.5.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text("📜", fontSize = 28.sp)
                            Text(
                                text = "No lyrics found yet",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tap Fetch to search LRCLIB & fallback sources.",
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom Compact Glass Action Capsule (Fetch, Save, Timing Nudge, Remove)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LyricsCapsuleShape16)
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), LyricsCapsuleShape16)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LyricsMiniActionPill(
                    label = "↻ Fetch",
                    accent = accent,
                    highlighted = record == null
                ) {
                    manager.triggerHapticFeedback(false)
                    wasRemovedManually = false
                    fetchEpoch++
                }

                if (record != null && record!!.syncedLines.isNotEmpty()) {
                    LyricsMiniActionPill(label = "−0.5s", accent = accent, highlighted = false) {
                        manager.triggerHapticFeedback(false)
                        syncOffsetMs = (syncOffsetMs - 500L).coerceIn(-15_000L, 15_000L)
                        MelovishLyricsRepository.setSyncOffsetMs(context, song.id, syncOffsetMs)
                    }
                    LyricsMiniActionPill(label = "+0.5s", accent = accent, highlighted = false) {
                        manager.triggerHapticFeedback(false)
                        syncOffsetMs = (syncOffsetMs + 500L).coerceIn(-15_000L, 15_000L)
                        MelovishLyricsRepository.setSyncOffsetMs(context, song.id, syncOffsetMs)
                    }
                }

                if (record != null && !record!!.isSavedLocally) {
                    LyricsMiniActionPill(label = "💾 Save", accent = accent, highlighted = true) {
                        manager.triggerHapticFeedback(true)
                        val cur = record ?: return@LyricsMiniActionPill
                        scope.launch {
                            val res = MelovishLyricsRepository.saveLyricsLocally(
                                context = context,
                                manager = manager,
                                song = song,
                                rawText = cur.rawText,
                                source = cur.source
                            )
                            record = cur.copy(isSavedLocally = true)
                            Toast.makeText(context, res.pathLabel, Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                if (record != null) {
                    LyricsMiniActionPill(label = "🗑", accent = Color(0xFFEF4444), highlighted = false) {
                        manager.triggerHapticFeedback(true)
                        scope.launch {
                            MelovishLyricsRepository.removeLyricsForSong(context, manager, song)
                            wasRemovedManually = true
                            record = null
                            syncOffsetMs = 0L
                            Toast.makeText(context, "Lyrics removed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsMiniActionPill(
    label: String,
    accent: Color,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(LyricsPillShape10)
            .background(if (highlighted) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f))
            .border(
                width = 0.8.dp,
                color = if (highlighted) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.20f),
                shape = LyricsPillShape10
            )
            .pressScale()
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

// Isolated Leaf Composable: O(log N) active-line tracking + density-aware centering
@UnstableApi
@Composable
private fun CenteredSyncedLyricsList(
    song: Song,
    lines: ImmutableList<SyncedLyricLine>,
    syncOffsetMs: Long,
    manager: MusicManager,
    accent: Color,
    onLongPressFlipBack: () -> Unit
) {
    val listState = rememberLazyListState()
    val latestOnFlipBack by rememberUpdatedState(onLongPressFlipBack)

    val activeIndex by remember(lines, song.id, syncOffsetMs) {
        derivedStateOf {
            if (lines.isEmpty() || manager.currentSong?.id != song.id) -1
            else MelovishLrcParser.findActiveLineIndex(lines, manager.currentPosition + syncOffsetMs)
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lines.isNotEmpty() && !listState.isScrollInProgress) {
            try {
                val layoutInfo = listState.layoutInfo
                val viewportHeight = layoutInfo.viewportSize.height
                val activeItemSize = layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == activeIndex }
                    ?.size
                    ?: (viewportHeight / 7).coerceAtLeast(48)
                val centerOffset = if (viewportHeight > 0) {
                    (layoutInfo.beforeContentPadding - ((viewportHeight - activeItemSize) / 2)).coerceAtMost(0)
                } else {
                    0
                }
                listState.animateScrollToItem(index = activeIndex, scrollOffset = centerOffset)
            } catch (_: Exception) {}
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = LyricsSyncedFadeMaskBrush,
                    blendMode = BlendMode.DstIn
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        manager.triggerHapticFeedback(true)
                        latestOnFlipBack()
                    }
                )
            },
        contentPadding = PaddingValues(vertical = 84.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(
            items = lines,
            key = { idx, line -> "${line.timeMs}_$idx" },
            contentType = { _, _ -> "immersive_centered_lyric_line" }
        ) { index, line ->
            val isActive = index == activeIndex
            val isPast = activeIndex >= 0 && index < activeIndex
            val targetColor = when {
                isActive -> Color.White
                isPast -> Color.White.copy(alpha = 0.42f)
                else -> Color.White.copy(alpha = 0.56f)
            }
            val animatedColor by animateColorAsState(
                targetValue = targetColor,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "centeredLyricColor"
            )
            val animatedScale by animateFloatAsState(
                targetValue = if (isActive) 1.08f else 0.92f,
                animationSpec = MelovishMotion.spatialSpring(),
                label = "centeredLyricScale"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = animatedScale
                        scaleY = animatedScale
                    }
                    .clip(LyricsLineShape12)
                    .then(
                        if (isActive) {
                            Modifier.background(accent.copy(alpha = 0.22f))
                        } else {
                            Modifier
                        }
                    )
                    .pointerInput(line.timeMs) {
                        detectTapGestures(
                            onTap = {
                                manager.triggerHapticFeedback(false)
                                if (manager.currentSong?.id == song.id) {
                                    manager.seekTo((line.timeMs - syncOffsetMs).coerceAtLeast(0L))
                                }
                            },
                            onLongPress = {
                                manager.triggerHapticFeedback(true)
                                latestOnFlipBack()
                            }
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = line.text,
                    color = animatedColor,
                    fontSize = if (isActive) 19.sp else 16.sp,
                    lineHeight = if (isActive) 25.sp else 22.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// =========================================================================
// 📌 ENHANCED LYRICS SHEET (Auto-Fetch on Open + Manual Search + Save + Remove)
// =========================================================================

@UnstableApi
@Composable
fun MelovishEnhancedLyricsDialog(
    song: Song,
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var isFetching by remember(song.id) { mutableStateOf(true) }
    var statusText by remember(song.id) { mutableStateOf("Loading lyrics...") }
    var record by remember(song.id) { mutableStateOf<LyricsRecord?>(null) }
    var isEditMode by remember(song.id) { mutableStateOf(false) }
    var editDraft by remember(song.id) { mutableStateOf("") }
    var showCustomSearch by remember(song.id) { mutableStateOf(false) }
    var customSearchTitle by remember(song.id) { mutableStateOf(MelovishLyricsRepository.cleanQueryMetadata(song.title)) }
    var customSearchArtist by remember(song.id) { mutableStateOf(MelovishLyricsRepository.cleanQueryMetadata(song.artist)) }
    var syncOffsetMs by remember(song.id) { mutableLongStateOf(MelovishLyricsRepository.getSyncOffsetMs(context, song.id)) }
    var fetchJob by remember(song.id) { mutableStateOf<Job?>(null) }

    DisposableEffect(song.id) {
        onDispose {
            fetchJob?.cancel()
            fetchJob = null
        }
    }

    BackHandler(enabled = isEditMode || showCustomSearch) {
        if (isEditMode) isEditMode = false
        else showCustomSearch = false
    }

    fun triggerOnlineFetch(titleOverride: String? = null, artistOverride: String? = null) {
        fetchJob?.cancel()
        fetchJob = scope.launch {
            isFetching = true
            isEditMode = false
            statusText = "Searching LRCLIB..."
            val fetched = MelovishLyricsRepository.fetchOnlineLyrics(
                song = song,
                customTitle = titleOverride,
                customArtist = artistOverride,
                bypassNegativeCache = true,
                onStatusUpdate = { st -> statusText = st }
            )
            record = fetched
            editDraft = fetched?.rawText ?: ""
            isFetching = false
            if (fetched == null) {
                Toast.makeText(context, "No online lyrics found. Try refining title/artist.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Auto-fetch ONLY when entering Lyrics sheet
    LaunchedEffect(song.id) {
        fetchJob?.cancel()
        fetchJob = scope.launch {
            isFetching = true
            statusText = "Checking local lyrics..."
            val local = MelovishLyricsRepository.loadLocalLyrics(context, manager, song)
            if (local != null) {
                record = local
                editDraft = local.rawText
                isFetching = false
            } else {
                statusText = "Searching LRCLIB..."
                val fetched = MelovishLyricsRepository.fetchOnlineLyrics(
                    song = song,
                    bypassNegativeCache = false,
                    onStatusUpdate = { st -> statusText = st }
                )
                record = fetched
                editDraft = fetched?.rawText ?: ""
                isFetching = false
            }
        }
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .imePadding()
                .navigationBarsPadding()
                .clip(LyricsSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, LyricsSheetShape28)
                .padding(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(LyricsHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lyrics", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        val metaLine = buildString {
                            append(song.title)
                            record?.let { r ->
                                append(" • ")
                                append(r.source.label)
                                if (r.isSynced) append(" (Synced)")
                            }
                        }
                        Text(
                            text = metaLine,
                            color = if (record != null) accent else Color(0xFF64748B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            if (isEditMode) {
                                fetchJob?.cancel()
                                isFetching = false
                                val cleaned = editDraft.trim()
                                scope.launch {
                                    if (cleaned.isNotBlank()) {
                                        val res = MelovishLyricsRepository.saveLyricsLocally(
                                            context = context,
                                            manager = manager,
                                            song = song,
                                            rawText = cleaned,
                                            source = LyricsProviderSource.MANUAL
                                        )
                                        val lines = MelovishLrcParser.parse(cleaned)
                                        record = LyricsRecord(
                                            rawText = cleaned,
                                            source = LyricsProviderSource.MANUAL,
                                            isSynced = lines.isNotEmpty(),
                                            isSavedLocally = true,
                                            syncedLines = lines
                                        )
                                        Toast.makeText(context, res.pathLabel, Toast.LENGTH_SHORT).show()
                                    } else {
                                        MelovishLyricsRepository.removeLyricsForSong(context, manager, song)
                                        record = null
                                    }
                                    isEditMode = false
                                }
                            } else {
                                editDraft = record?.rawText ?: ""
                                isEditMode = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = LyricsPillShape10,
                        modifier = Modifier.pressScale()
                    ) {
                        Text(if (isEditMode) "Save" else "Edit", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Action Chips Row (Manual Fetch, Custom Search, Save .lrc, Sync Timing, Remove)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "act_fetch") {
                        SheetActionChip(
                            text = if (isFetching) "Fetching..." else "🌐 Fetch Online",
                            accent = accent,
                            textColor = textColor,
                            cardBg = cardBg,
                            borderBrush = glassBorderBrush,
                            highlighted = record == null && !isFetching
                        ) {
                            if (!isFetching) {
                                manager.triggerHapticFeedback(false)
                                triggerOnlineFetch()
                            }
                        }
                    }

                    item(key = "act_custom_search") {
                        SheetActionChip(
                            text = "🔍 Refine Query",
                            accent = accent,
                            textColor = textColor,
                            cardBg = cardBg,
                            borderBrush = glassBorderBrush,
                            highlighted = showCustomSearch
                        ) {
                            manager.triggerHapticFeedback(false)
                            showCustomSearch = !showCustomSearch
                        }
                    }

                    if (record != null && !isEditMode) {
                        item(key = "act_save") {
                            SheetActionChip(
                                text = if (record!!.isSavedLocally) "✓ Saved .lrc" else "💾 Save .lrc",
                                accent = accent,
                                textColor = textColor,
                                cardBg = cardBg,
                                borderBrush = glassBorderBrush,
                                highlighted = !record!!.isSavedLocally
                            ) {
                                manager.triggerHapticFeedback(true)
                                val cur = record ?: return@SheetActionChip
                                scope.launch {
                                    val res = MelovishLyricsRepository.saveLyricsLocally(
                                        context = context,
                                        manager = manager,
                                        song = song,
                                        rawText = cur.rawText,
                                        source = cur.source
                                    )
                                    record = cur.copy(isSavedLocally = true)
                                    Toast.makeText(context, res.pathLabel, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        if (record!!.syncedLines.isNotEmpty()) {
                            item(key = "act_sync_minus") {
                                SheetActionChip(
                                    text = "−0.5s",
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    borderBrush = glassBorderBrush,
                                    highlighted = false
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    syncOffsetMs = (syncOffsetMs - 500L).coerceIn(-15_000L, 15_000L)
                                    MelovishLyricsRepository.setSyncOffsetMs(context, song.id, syncOffsetMs)
                                }
                            }
                            item(key = "act_sync_plus") {
                                SheetActionChip(
                                    text = "+0.5s (${String.format(Locale.US, "%+.1fs", syncOffsetMs / 1000f)})",
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    borderBrush = glassBorderBrush,
                                    highlighted = syncOffsetMs != 0L
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    syncOffsetMs = (syncOffsetMs + 500L).coerceIn(-15_000L, 15_000L)
                                    MelovishLyricsRepository.setSyncOffsetMs(context, song.id, syncOffsetMs)
                                }
                            }
                        }

                        item(key = "act_remove") {
                            SheetActionChip(
                                text = "🗑 Remove",
                                accent = Color(0xFFEF4444),
                                textColor = Color(0xFFEF4444),
                                cardBg = Color(0x1AEF4444),
                                borderBrush = LyricsRemoveChipBorderBrush,
                                highlighted = false
                            ) {
                                manager.triggerHapticFeedback(true)
                                fetchJob?.cancel()
                                isFetching = false
                                scope.launch {
                                    MelovishLyricsRepository.removeLyricsForSong(context, manager, song)
                                    record = null
                                    editDraft = ""
                                    syncOffsetMs = 0L
                                    Toast.makeText(context, "Lyrics removed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }

                // Expandable Refine Query Form (for messy filenames)
                AnimatedVisibility(
                    visible = showCustomSearch,
                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(LyricsCapsuleShape16)
                            .background(cardBg)
                            .border(1.1.dp, glassBorderBrush, LyricsCapsuleShape16)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customSearchTitle,
                                onValueChange = { customSearchTitle = it },
                                placeholder = { Text("Song title", fontSize = 12.sp) },
                                singleLine = true,
                                shape = LyricsLineShape12,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = textColor,
                                    unfocusedTextColor = textColor,
                                    focusedContainerColor = cardBg,
                                    unfocusedContainerColor = cardBg,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                                    cursorColor = accent
                                )
                            )
                            OutlinedTextField(
                                value = customSearchArtist,
                                onValueChange = { customSearchArtist = it },
                                placeholder = { Text("Artist", fontSize = 12.sp) },
                                singleLine = true,
                                shape = LyricsLineShape12,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = textColor,
                                    unfocusedTextColor = textColor,
                                    focusedContainerColor = cardBg,
                                    unfocusedContainerColor = cardBg,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                                    cursorColor = accent
                                )
                            )
                        }
                        Button(
                            onClick = {
                                manager.triggerHapticFeedback(false)
                                showCustomSearch = false
                                triggerOnlineFetch(customSearchTitle.trim(), customSearchArtist.trim())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = LyricsPillShape10,
                            modifier = Modifier.fillMaxWidth().height(40.dp).pressScale()
                        ) {
                            Text("Search All Lyric Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Body (Strictly Centered Typography in Melovish Style)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isFetching -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                                    Text(statusText, color = Color(0xFF64748B), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        isEditMode -> {
                            OutlinedTextField(
                                value = editDraft,
                                onValueChange = { editDraft = it },
                                placeholder = { Text("Paste plain or synced [00:12.50] LRC lyrics here...", color = Color(0xFF64748B)) },
                                modifier = Modifier.fillMaxSize(),
                                shape = LyricsCapsuleShape16,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = textColor,
                                    unfocusedTextColor = textColor,
                                    focusedContainerColor = cardBg,
                                    unfocusedContainerColor = cardBg,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                                    cursorColor = accent
                                )
                            )
                        }

                        record != null && record!!.syncedLines.isNotEmpty() -> {
                            SheetCenteredSyncedLyrics(
                                song = song,
                                lines = record!!.syncedLines,
                                syncOffsetMs = syncOffsetMs,
                                manager = manager,
                                textColor = textColor,
                                accent = accent
                            )
                        }

                        record != null && record!!.rawText.isNotBlank() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = record!!.rawText,
                                    color = textColor,
                                    fontSize = 16.sp,
                                    lineHeight = 27.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        else -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("📜", fontSize = 36.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "No lyrics found for \"${song.title}\"",
                                        color = textColor,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Tap Fetch Online, Refine Query, or Edit to paste lyrics.",
                                        color = Color(0xFF64748B),
                                        fontSize = 12.5.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        if (isEditMode) isEditMode = false else dismissSheet()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = LyricsLineShape12
                ) {
                    Text(if (isEditMode) "Cancel Edit" else "Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun SheetCenteredSyncedLyrics(
    song: Song,
    lines: ImmutableList<SyncedLyricLine>,
    syncOffsetMs: Long,
    manager: MusicManager,
    textColor: Color,
    accent: Color
) {
    val lrcListState = rememberLazyListState()
    val activeLineIndex by remember(lines, song.id, syncOffsetMs) {
        derivedStateOf {
            if (lines.isEmpty() || manager.currentSong?.id != song.id) -1
            else MelovishLrcParser.findActiveLineIndex(lines, manager.currentPosition + syncOffsetMs)
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && lines.isNotEmpty() && !lrcListState.isScrollInProgress) {
            try {
                val layoutInfo = lrcListState.layoutInfo
                val viewportHeight = layoutInfo.viewportSize.height
                val activeItemSize = layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == activeLineIndex }
                    ?.size
                    ?: (viewportHeight / 8).coerceAtLeast(48)
                val centerOffset = if (viewportHeight > 0) {
                    (layoutInfo.beforeContentPadding - ((viewportHeight - activeItemSize) / 2)).coerceAtMost(0)
                } else {
                    0
                }
                lrcListState.animateScrollToItem(index = activeLineIndex, scrollOffset = centerOffset)
            } catch (_: Exception) {}
        }
    }

    LazyColumn(
        state = lrcListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 28.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(
            items = lines,
            key = { idx, line -> "${line.timeMs}_$idx" },
            contentType = { _, _ -> "sheet_centered_lrc_line" }
        ) { index, line ->
            val isActiveLine = index == activeLineIndex
            val lineColor by animateColorAsState(
                targetValue = if (isActiveLine) accent else textColor.copy(alpha = 0.50f),
                animationSpec = MelovishMotion.effectSpring(),
                label = "sheetLrcColor"
            )
            val lineScale by animateFloatAsState(
                targetValue = if (isActiveLine) 1.07f else 0.94f,
                animationSpec = MelovishMotion.spatialSpring(),
                label = "sheetLrcScale"
            )
            Text(
                text = line.text,
                color = lineColor,
                fontSize = if (isActiveLine) 19.sp else 16.sp,
                lineHeight = if (isActiveLine) 26.sp else 23.sp,
                fontWeight = if (isActiveLine) FontWeight.ExtraBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = lineScale
                        scaleY = lineScale
                    }
                    .clip(LyricsLineShape12)
                    .background(if (isActiveLine) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable {
                        manager.triggerHapticFeedback(false)
                        if (manager.currentSong?.id == song.id) {
                            manager.seekTo((line.timeMs - syncOffsetMs).coerceAtLeast(0L))
                        }
                    }
                    .padding(vertical = 6.dp, horizontal = 10.dp)
            )
        }
    }
}

@Composable
private fun SheetActionChip(
    text: String,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val highlightedBorder = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    Box(
        modifier = Modifier
            .clip(LyricsLineShape12)
            .background(if (highlighted) accent else cardBg)
            .border(
                width = 1.1.dp,
                brush = if (highlighted) highlightedBorder else borderBrush,
                shape = LyricsLineShape12
            )
            .pressScale()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (highlighted) Color.White else textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
