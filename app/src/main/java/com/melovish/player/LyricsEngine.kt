package com.melovish.player

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

// =========================================================================
// 📌 ON-DEMAND LRCLIB LYRICS ENGINE + INDIAN/YOUTUBE TITLE CLEANER
// =========================================================================

@Immutable
data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

@Immutable
data class OnlineLyricsResult(
    val lyricsText: String,
    val isSynced: Boolean,
    val matchedTitle: String = "",
    val matchedArtist: String = "",
    val errorMessage: String? = null
)

object LyricsEngine {
    private const val PREFS_NAME = "melovish_lyrics_prefs_v1"
    private const val USER_AGENT = "Melovish v1.0.3 (https://melovish.app)"
    private var prefs: SharedPreferences? = null
    private var isInitializingPrefs = false

    private val _isFullScreenImmersiveMode = mutableStateOf(true)

    // Toggleable in Settings -> Player Settings:
    // true = Full-Screen Immersive Overlay (Option B), false = Flip over Album Art (Option A)
    var isFullScreenImmersiveMode: Boolean
        get() = _isFullScreenImmersiveMode.value
        set(value) {
            _isFullScreenImmersiveMode.value = value
            if (!isInitializingPrefs) {
                prefs?.edit()?.putBoolean("full_screen_immersive_lyrics", value)?.apply()
            }
        }

    private val lrcTimestampRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val promoSiteRegex = Regex(
        """(?i)(?:pagalworld|ghantalele|djmaza|songsmp3|mp3mad|mirchifun|hungama|wynk|jiosaavn|gaana|pendujatt|mr-?jatt|naasongs|djpunjab|pagalfree|mrjatt|songspk|mymp3song|wapking|raagsong|khatrimaza)[\w.\-]*"""
    )
    private val domainRegex = Regex("""(?i)\b\w+\.(?:com|co|in|net|org|info|pw|me|club|top|xyz|tv|mp3)\b""")
    private val videoJunkRegex = Regex(
        """(?i)\b(?:official\s*(?:music\s*)?video|full\s*(?:hd\s*)?(?:video|song|audio)|lyrical\s*video|lyric\s*video|audio\s*song|video\s*song|320\s*kbps|128\s*kbps|192\s*kbps|hd|4k|uhd|hq|slowed\s*(?:\+|&|and)?\s*reverb|lofi\s*mix|remix|status|ringtone|new\s*bhojpuri\s*song|bhakti\s*song|bhojpuri\s*song)\b"""
    )
    private val bracketsRegex = Regex("""[\(\[\{][^)\]\}]*[\)\]\}]""")
    private val leadingTrackNumRegex = Regex("""^\s*\d{1,3}[\s.\-_]+""")
    private val multiSpaceRegex = Regex("""\s+""")

    @Synchronized
    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            isInitializingPrefs = true
            try {
                isFullScreenImmersiveMode = prefs?.getBoolean("full_screen_immersive_lyrics", true) ?: true
            } finally {
                isInitializingPrefs = false
            }
        }
    }

    fun parseSyncedLines(raw: String): List<SyncedLyricLine> {
        if (raw.isBlank()) return emptyList()
        val result = ArrayList<SyncedLyricLine>(48)
        raw.lines().forEach { line ->
            val matches = lrcTimestampRegex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val lyricText = line.replace(lrcTimestampRegex, "").trim()
                if (lyricText.isNotBlank()) {
                    matches.forEach { m ->
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = m.groupValues[3]
                        val ms = when (fracStr.length) {
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            3 -> fracStr.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        result.add(SyncedLyricLine((min * 60_000L) + (sec * 1_000L) + ms, lyricText))
                    }
                }
            }
        }
        return result.sortedBy { it.timeMs }
    }

    /**
     * Cleans Bollywood, Old, Bhojpuri, Bhakti, Album & YouTube filenames/tags
     * before querying LRCLIB.
     */
    fun cleanTrackMetadata(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = rawTitle
            .replace("_", " ")
            .replace("|", " - ")
            .replace("•", " - ")
        title = promoSiteRegex.replace(title, " ")
        title = domainRegex.replace(title, " ")
        title = bracketsRegex.replace(title, " ")
        title = videoJunkRegex.replace(title, " ")
        title = leadingTrackNumRegex.replace(title, "")
        title = title.trim(' ', '-', '–', '_', '.', ',')

        var artist = rawArtist
            .replace("_", " ")
        if (artist.equals("<unknown>", ignoreCase = true) || artist.equals("Unknown Artist", ignoreCase = true) || artist.equals("Unknown", ignoreCase = true)) {
            artist = ""
        }
        artist = promoSiteRegex.replace(artist, " ")
        artist = domainRegex.replace(artist, " ")
        artist = bracketsRegex.replace(artist, " ")
        artist = artist.split(",", "&", "/", "feat.", "ft.", "featuring", ignoreCase = true)
            .firstOrNull()?.trim() ?: ""

        // If YouTube filename is "Song Title - Artist Name", split cleanly
        if (artist.isBlank() && (title.contains(" - ") || title.contains(" – "))) {
            val parts = title.split(" - ", " – ").map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size >= 2) {
                title = parts[0]
                artist = parts[1]
            }
        }

        title = multiSpaceRegex.replace(title, " ").trim()
        artist = multiSpaceRegex.replace(artist, " ").trim()
        return title to artist
    }

    private fun getCacheFile(context: Context, songId: Long): File {
        val dir = File(context.applicationContext.filesDir, "lyrics_cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "song_${songId}.lrc")
    }

    suspend fun loadCachedLyrics(context: Context, songId: Long): String? = withContext(Dispatchers.IO) {
        try {
            val f = getCacheFile(context, songId)
            if (f.exists() && f.length() > 0L) f.readText() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveCachedLyrics(context: Context, songId: Long, text: String) = withContext(Dispatchers.IO) {
        try {
            val f = getCacheFile(context, songId)
            if (text.isBlank()) {
                if (f.exists()) f.delete()
            } else {
                f.writeText(text)
            }
        } catch (_: Exception) {}
    }

    private fun httpGetJson(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 8000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun extractFromRecord(obj: JSONObject): OnlineLyricsResult? {
        val synced = obj.optString("syncedLyrics", "").trim()
        val plain = obj.optString("plainLyrics", "").trim()
        val trackName = obj.optString("trackName", "")
        val artistName = obj.optString("artistName", "")
        return when {
            synced.isNotBlank() && synced != "null" -> OnlineLyricsResult(synced, true, trackName, artistName)
            plain.isNotBlank() && plain != "null" -> OnlineLyricsResult(plain, false, trackName, artistName)
            else -> null
        }
    }

    private fun pickBestFromSearchArray(jsonStr: String, durationSec: Int): OnlineLyricsResult? {
        val arr = try { JSONArray(jsonStr) } catch (_: Exception) { return null }
        if (arr.length() == 0) return null

        var bestSynced: Pair<OnlineLyricsResult, Int>? = null
        var bestPlain: Pair<OnlineLyricsResult, Int>? = null

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val extracted = extractFromRecord(obj) ?: continue
            val recDur = obj.optDouble("duration", -1.0).toInt()
            val durDiff = if (durationSec > 0 && recDur > 0) abs(durationSec - recDur) else 999

            if (extracted.isSynced) {
                if (bestSynced == null || durDiff < bestSynced.second) {
                    bestSynced = extracted to durDiff
                }
            } else {
                if (bestPlain == null || durDiff < bestPlain.second) {
                    bestPlain = extracted to durDiff
                }
            }
        }
        return bestSynced?.first ?: bestPlain?.first
    }

    /**
     * Strictly on-demand LRCLIB fetch (only called when user explicitly taps Fetch Lyrics).
     * 4-pass lookup catches Bollywood, Old, Bhojpuri, Bhakti, Album, English & YouTube songs.
     */
    suspend fun fetchOnlineLyrics(song: Song): OnlineLyricsResult = withContext(Dispatchers.IO) {
        val (cleanTitle, cleanArtist) = cleanTrackMetadata(song.title, song.artist)
        if (cleanTitle.isBlank()) {
            return@withContext OnlineLyricsResult("", false, errorMessage = "Track title is empty.")
        }

        val durSec = (song.duration / 1000L).toInt().coerceIn(0, 3600)
        val cleanAlbum = song.album.takeIf {
            it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) && !it.equals("<unknown>", ignoreCase = true)
        } ?: ""

        // Pass 1: Exact /api/get with title + artist + album + duration
        if (cleanArtist.isNotBlank()) {
            val sb = StringBuilder("https://lrclib.net/api/get?track_name=${enc(cleanTitle)}&artist_name=${enc(cleanArtist)}")
            if (cleanAlbum.isNotBlank()) sb.append("&album_name=${enc(cleanAlbum)}")
            if (durSec > 0) sb.append("&duration=$durSec")
            httpGetJson(sb.toString())?.let { body ->
                try {
                    extractFromRecord(JSONObject(body))?.let { return@withContext it }
                } catch (_: Exception) {}
            }

            // Pass 2: /api/get without album (LRCLIB rejects remaster/album mismatches)
            if (cleanAlbum.isNotBlank()) {
                val sb2 = StringBuilder("https://lrclib.net/api/get?track_name=${enc(cleanTitle)}&artist_name=${enc(cleanArtist)}")
                if (durSec > 0) sb2.append("&duration=$durSec")
                httpGetJson(sb2.toString())?.let { body ->
                    try {
                        extractFromRecord(JSONObject(body))?.let { return@withContext it }
                    } catch (_: Exception) {}
                }
            }

            // Pass 3: Broad /api/search with title + primary artist
            val qWithArtist = "$cleanTitle $cleanArtist"
            httpGetJson("https://lrclib.net/api/search?q=${enc(qWithArtist)}")?.let { body ->
                pickBestFromSearchArray(body, durSec)?.let { return@withContext it }
            }
        }

        // Pass 4: Broad /api/search with cleaned title only (great for Bhojpuri, Bhakti, YouTube & Old songs)
        httpGetJson("https://lrclib.net/api/search?q=${enc(cleanTitle)}")?.let { body ->
            pickBestFromSearchArray(body, durSec)?.let { return@withContext it }
        }

        OnlineLyricsResult(
            lyricsText = "",
            isSynced = false,
            errorMessage = "No lyrics found on LRCLIB for \"$cleanTitle\"."
        )
    }
}

// =========================================================================
// 📌 OPTION A: FLIP-OVER-ALBUM-ART SYNCED LYRICS CARD
// =========================================================================

@UnstableApi
@Composable
fun FlipOverArtLyricsCard(
    song: Song,
    manager: MusicManager,
    accent: Color,
    textColor: Color,
    isDark: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawLyrics by remember(song.id) { mutableStateOf("") }
    var isLoadingLocal by remember(song.id) { mutableStateOf(true) }
    var isFetchingOnline by remember(song.id) { mutableStateOf(false) }
    var statusMessage by remember(song.id) { mutableStateOf<String?>(null) }

    // Load local/embedded/cached lyrics only (zero automatic internet calls)
    LaunchedEffect(song.id) {
        isLoadingLocal = true
        statusMessage = null
        val local = manager.loadLyricsForSong(song)
        rawLyrics = if (!local.isNullOrBlank()) {
            local
        } else {
            LyricsEngine.loadCachedLyrics(context, song.id) ?: ""
        }
        isLoadingLocal = false
    }

    val syncedLines = remember(rawLyrics) { LyricsEngine.parseSyncedLines(rawLyrics) }
    val listState = rememberLazyListState()

    val activeLineIndex by remember(syncedLines, song.id) {
        derivedStateOf {
            if (syncedLines.isEmpty() || manager.currentSong?.id != song.id) -1
            else syncedLines.indexOfLast { it.timeMs <= manager.currentPosition }
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && syncedLines.isNotEmpty()) {
            try {
                listState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .background(if (isDark) Color(0xBB0B101D) else Color(0xDDFFFFFF))
            .border(1.4.dp, manager.getGlassBorderBrush(), RoundedCornerShape(28.dp))
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (syncedLines.isNotEmpty()) "Synced Lyrics" else "Lyrics",
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isFetchingOnline) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.18f))
                                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    isFetchingOnline = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = LyricsEngine.fetchOnlineLyrics(song)
                                        isFetchingOnline = false
                                        if (res.lyricsText.isNotBlank()) {
                                            rawLyrics = res.lyricsText
                                            LyricsEngine.saveCachedLyrics(context, song.id, res.lyricsText)
                                            manager.saveCustomLyrics(song.id, res.lyricsText)
                                            Toast.makeText(
                                                context,
                                                if (res.isSynced) "Synced lyrics saved offline!" else "Lyrics saved offline!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            statusMessage = res.errorMessage ?: "Could not fetch lyrics."
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("🌐 Fetch", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .bounceClick { onClose() }
                            .clip(CircleShape)
                            .background(manager.getCurrentSurfaceColor())
                            .border(1.dp, manager.getGlassBorderBrush(), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoadingLocal || isFetchingOnline -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(30.dp), strokeWidth = 2.8.dp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isFetchingOnline) "Fetching from LRCLIB..." else "Loading lyrics...",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.5.sp
                            )
                        }
                    }
                    syncedLines.isNotEmpty() -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(syncedLines, key = { idx, line -> "${line.timeMs}_$idx" }) { idx, line ->
                                val isActive = idx == activeLineIndex
                                val lineColor by animateColorAsState(
                                    targetValue = if (isActive) accent else textColor.copy(alpha = 0.48f),
                                    animationSpec = MelovishMotion.effectSpring(),
                                    label = "flipLrcColor"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.06f else 0.98f,
                                    animationSpec = MelovishMotion.spatialSpring(),
                                    label = "flipLrcScale"
                                )
                                Text(
                                    text = line.text,
                                    color = lineColor,
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            manager.seekTo(line.timeMs)
                                        }
                                        .padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                    rawLyrics.isNotBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = rawLyrics,
                                color = textColor,
                                fontSize = 14.5.sp,
                                lineHeight = 23.sp
                            )
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("📜", fontSize = 32.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = statusMessage ?: "No local lyrics saved for this track.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(true)
                                    isFetchingOnline = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = LyricsEngine.fetchOnlineLyrics(song)
                                        isFetchingOnline = false
                                        if (res.lyricsText.isNotBlank()) {
                                            rawLyrics = res.lyricsText
                                            LyricsEngine.saveCachedLyrics(context, song.id, res.lyricsText)
                                            manager.saveCustomLyrics(song.id, res.lyricsText)
                                        } else {
                                            statusMessage = res.errorMessage ?: "No lyrics found."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.pressScale()
                            ) {
                                Text("Fetch Online Lyrics", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 OPTION B: FULL-SCREEN IMMERSIVE SYNCED LYRICS OVERLAY (APPLE MUSIC STYLE)
// =========================================================================

@UnstableApi
@Composable
fun FullScreenImmersiveLyricsOverlay(
    song: Song,
    albumArtBitmap: Bitmap?,
    manager: MusicManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = manager.accentColor
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BackHandler(onBack = onDismiss)

    var rawLyrics by remember(song.id) { mutableStateOf("") }
    var isLoadingLocal by remember(song.id) { mutableStateOf(true) }
    var isFetchingOnline by remember(song.id) { mutableStateOf(false) }
    var statusMessage by remember(song.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(song.id) {
        isLoadingLocal = true
        statusMessage = null
        val local = manager.loadLyricsForSong(song)
        rawLyrics = if (!local.isNullOrBlank()) {
            local
        } else {
            LyricsEngine.loadCachedLyrics(context, song.id) ?: ""
        }
        isLoadingLocal = false
    }

    val syncedLines = remember(rawLyrics) { LyricsEngine.parseSyncedLines(rawLyrics) }
    val listState = rememberLazyListState()

    val activeLineIndex by remember(syncedLines, song.id) {
        derivedStateOf {
            if (syncedLines.isEmpty() || manager.currentSong?.id != song.id) -1
            else syncedLines.indexOfLast { it.timeMs <= manager.currentPosition }
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && syncedLines.isNotEmpty()) {
            try {
                listState.animateScrollToItem((activeLineIndex - 2).coerceAtLeast(0))
            } catch (_: Exception) {}
        }
    }

    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D16))
    ) {
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(32.dp)
                    .graphicsLayer { alpha = 0.72f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.58f),
                            Color.Black.copy(alpha = 0.68f),
                            Color.Black.copy(alpha = 0.84f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusTop + 8.dp)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    GlassBackButton(isDark = true, onClick = onDismiss)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (song.artist.isNotBlank()) song.artist else "Unknown Artist",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (!isFetchingOnline) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                            .pressScale()
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                isFetchingOnline = true
                                statusMessage = null
                                scope.launch {
                                    val res = LyricsEngine.fetchOnlineLyrics(song)
                                    isFetchingOnline = false
                                    if (res.lyricsText.isNotBlank()) {
                                        rawLyrics = res.lyricsText
                                        LyricsEngine.saveCachedLyrics(context, song.id, res.lyricsText)
                                        manager.saveCustomLyrics(song.id, res.lyricsText)
                                        Toast.makeText(
                                            context,
                                            if (res.isSynced) "Synced lyrics downloaded!" else "Lyrics downloaded!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        statusMessage = res.errorMessage ?: "No lyrics found."
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("🌐 Fetch", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Immersive Lyrics Body
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoadingLocal || isFetchingOnline -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = accent, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (isFetchingOnline) "Searching LRCLIB..." else "Loading lyrics...",
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    syncedLines.isNotEmpty() -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(syncedLines, key = { idx, line -> "${line.timeMs}_$idx" }) { idx, line ->
                                val isActive = idx == activeLineIndex
                                val lineColor by animateColorAsState(
                                    targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.36f),
                                    animationSpec = MelovishMotion.effectSpring(),
                                    label = "immLrcColor"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.07f else 0.96f,
                                    animationSpec = MelovishMotion.spatialSpring(),
                                    label = "immLrcScale"
                                )
                                Text(
                                    text = line.text,
                                    color = lineColor,
                                    fontSize = 22.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = if (isActive) FontWeight.Black else FontWeight.Bold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            manager.seekTo(line.timeMs)
                                        }
                                        .padding(vertical = 3.dp)
                                )
                            }
                        }
                    }
                    rawLyrics.isNotBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = rawLyrics,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 18.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("📜", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = statusMessage ?: "No lyrics saved for \"${song.title}\"",
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(true)
                                    isFetchingOnline = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = LyricsEngine.fetchOnlineLyrics(song)
                                        isFetchingOnline = false
                                        if (res.lyricsText.isNotBlank()) {
                                            rawLyrics = res.lyricsText
                                            LyricsEngine.saveCachedLyrics(context, song.id, res.lyricsText)
                                            manager.saveCustomLyrics(song.id, res.lyricsText)
                                        } else {
                                            statusMessage = res.errorMessage ?: "No lyrics found on LRCLIB."
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp).pressScale()
                            ) {
                                Text("🌐 Fetch Online Lyrics", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Compact Bottom Scrubber + Transport Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                MelovishPlayerScrubber(
                    song = song,
                    currentPositionMs = manager.currentPosition,
                    durationMs = song.duration.coerceAtLeast(1L),
                    accentColor = accent,
                    textColor = Color.White.copy(alpha = 0.78f),
                    isDark = true,
                    isWaveformEnabled = manager.isWaveformSeekbarEnabled,
                    loopStartMs = manager.abLoopStartMs,
                    loopEndMs = manager.abLoopEndMs,
                    isAbLoopActive = manager.isAbLoopActive,
                    onSeek = {
                        manager.triggerHapticFeedback(false)
                        manager.seekTo(it)
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PreviousControlIcon(
                        tint = Color.White,
                        modifier = Modifier.bounceClick {
                            manager.triggerHapticFeedback(false)
                            manager.playPrevious()
                        }
                    )
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .bounceClick(scaleDown = 0.90f) {
                                manager.triggerHapticFeedback(true)
                                manager.togglePlayPause()
                            }
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = manager.isPlaying,
                            transitionSpec = {
                                (fadeIn(tween(120)) + scaleIn(initialScale = 0.75f)) togetherWith
                                    (fadeOut(tween(90)) + scaleOut(targetScale = 0.75f))
                            },
                            label = "immPlayPauseMorph"
                        ) { playing ->
                            if (playing) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(modifier = Modifier.size(5.5.dp, 20.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0F172A)))
                                    Box(modifier = Modifier.size(5.5.dp, 20.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0F172A)))
                                }
                            } else {
                                Canvas(modifier = Modifier.size(22.dp).offset(x = 1.5.dp)) {
                                    val path = Path().apply {
                                        moveTo(size.width * 0.18f, size.height * 0.12f)
                                        lineTo(size.width * 0.88f, size.height * 0.50f)
                                        lineTo(size.width * 0.18f, size.height * 0.88f)
                                        close()
                                    }
                                    drawPath(path, color = Color(0xFF0F172A))
                                }
                            }
                        }
                    }
                    NextControlIcon(
                        tint = Color.White,
                        modifier = Modifier.bounceClick {
                            manager.triggerHapticFeedback(false)
                            manager.playNext()
                        }
                    )
                }
            }
        }
    }
}
